package io.legado.app.core.host.anvilweight

import kotlin.math.min

/**
 * 耗能排序主机：热容与投料量双权重打分，输出 TopK 与逐条贡献分解。
 *
 * 排版约定：
 * 1. 校验顺序先于计算：空序列 → K 非法 → 非有限值 → 负值；越界以错误码收口，不抛异常。
 * 2. 归一化按本批最大值取比：最大者归一为 1，其余按比例缩到 [0,1]；最大值为 0 时
 *    归一值记 0，避免除零后得 NaN。
 * 3. 排序按 score 降序，平局保留送入顺序；名次从 1 起编，与 TopK 截取口径一致。
 * 4. 纯 JVM：无平台依赖与协程，时间由 nowMs 入参携带，不读系统时钟。
 */
class AnvilWeightHost {

    /** 依据模型输入排序分解，返回三态之一；非法入参以错误码收口。 */
    fun resolve(model: AnvilWeightModel): AnvilWeightState {
        val items = model.items

        // 空序列先拦截：没有条目，最大值归一与 TopK 都无从建立。
        if (items.isEmpty()) {
            val stats = AnvilWeightStats.Empty.copy(errorCode = AnvilWeightStats.CODE_EMPTY)
            return AnvilWeightState.Empty("条目序列为空：无可排序对象")
        }

        // K 校验：非正条数没有截取意义，先于条目字段拦下。
        if (model.k <= 0) {
            val stats = AnvilWeightStats.Empty.copy(errorCode = AnvilWeightStats.CODE_INVALID_K)
            return AnvilWeightState.Failed(stats, "TopK 条数必须为正：k=${model.k}")
        }

        // 非有限值扫描：NaN 与无穷会污染归一化与求和，先整段拦下并给出错误码。
        for (item in items) {
            if (!item.massKg.isFinite() || !item.capacityKJ.isFinite() || !item.riseK.isFinite()) {
                val stats = AnvilWeightStats.Empty.copy(errorCode = AnvilWeightStats.CODE_NONFINITE)
                return AnvilWeightState.Failed(stats, "字段含非有限值：name=${item.name}")
            }
        }

        // 负值扫描：质量、热容、温升均不为负，否则耗能估算无物理意义。
        for (item in items) {
            if (item.massKg < 0.0 || item.capacityKJ < 0.0 || item.riseK < 0.0) {
                val stats = AnvilWeightStats.Empty.copy(errorCode = AnvilWeightStats.CODE_NEGATIVE)
                return AnvilWeightState.Failed(stats, "字段出现负值：name=${item.name}")
            }
        }

        val stats = compute(items, model.mode, model.k)
        return AnvilWeightState.Ready(stats)
    }

    /** 两套权重系数：热容优先 0.7 / 0.3，投料优先 0.3 / 0.7，系数和恒为 1。 */
    private fun weights(mode: AnvilWeightMode): Pair<Double, Double> = when (mode) {
        AnvilWeightMode.CAPACITY_FIRST ->
            AnvilWeightStats.ALPHA_CAPACITY_FIRST to AnvilWeightStats.BETA_CAPACITY_FIRST
        AnvilWeightMode.MASS_FIRST ->
            AnvilWeightStats.ALPHA_MASS_FIRST to AnvilWeightStats.BETA_MASS_FIRST
    }

    /** 模式中文标签：展示层直读，不把枚举名散到界面文案里。 */
    fun modeLabel(mode: AnvilWeightMode): String = when (mode) {
        AnvilWeightMode.CAPACITY_FIRST -> "热容优先"
        AnvilWeightMode.MASS_FIRST -> "投料优先"
    }

    /** 按名查名次：未命中返回 -1，不回传 null，调用方按 -1 判缺。 */
    fun rankOf(stats: AnvilWeightStats, name: String): Int {
        val match = stats.entries.firstOrNull { it.name == name }
        return match?.rank ?: -1
    }

    /** 按名次回查条目名：名次越界返回空串，展示层据此判缺，不取空对象。 */
    fun nameAtRank(stats: AnvilWeightStats, rank: Int): String {
        val match = stats.entries.firstOrNull { it.rank == rank }
        return match?.name ?: ""
    }

    /** 批量排序：归一化、打分、分解、名次、TopK 与耗能汇总一次算齐。 */
    private fun compute(
        items: List<AnvilWeightItem>,
        mode: AnvilWeightMode,
        k: Int
    ): AnvilWeightStats {
        // 先取本批最大值：归一化基准只看本批，不引外部阈值，换一批数据口径仍自洽。
        val maxMass = items.maxOf { it.massKg }
        val maxCapacity = items.maxOf { it.capacityKJ }
        val (alpha, beta) = weights(mode)

        val totalEnergy = items.sumOf { it.massKg * it.capacityKJ * it.riseK }

        // 逐条算耗能与归一化：最大值为 0 时分母记 1，归一值落 0，不产生 NaN。
        val raw = items.map { item ->
            val energy = item.massKg * item.capacityKJ * item.riseK
            val normMass = if (maxMass > 0.0) item.massKg / maxMass else 0.0
            val normCapacity = if (maxCapacity > 0.0) item.capacityKJ / maxCapacity else 0.0
            val capacityPart = alpha * normCapacity
            val massPart = beta * normMass
            val score = capacityPart + massPart
            val energyShare = if (totalEnergy > 0.0) energy / totalEnergy else 0.0
            Triple(item, energy, AnvilWeightEntry(
                name = item.name,
                energy = energy,
                normMass = normMass,
                normCapacity = normCapacity,
                capacityPart = capacityPart,
                massPart = massPart,
                score = score,
                rank = 0,
                energyShare = energyShare
            ))
        }

        // 降序排名：sortedByDescending 为稳定排序，同 score 保持原送入顺序。
        val ordered = raw.sortedByDescending { it.third.score }
        val entries = ordered.mapIndexed { index, triple ->
            triple.third.copy(rank = index + 1)
        }

        // TopK 截断：K 大于条目数时取全量，不补空条目。
        val kActual = min(k, entries.size)
        val topK = entries.take(kActual)

        val maxEnergy = entries.maxOf { it.energy }
        val minEnergy = entries.minOf { it.energy }
        val averageEnergy = if (entries.isNotEmpty()) totalEnergy / entries.size else 0.0
        val energySpread = maxEnergy - minEnergy
        val scoreMax = entries.maxOf { it.score }
        val scoreMin = entries.minOf { it.score }
        val scoreGap = scoreMax - scoreMin
        // 归一化求和：两条支路各自的本批归一总量，供核对权重有没有压偏某一侧。
        val totalNormMass = entries.sumOf { it.normMass }
        val totalNormCapacity = entries.sumOf { it.normCapacity }
        val capacityDominant = alpha >= beta
        val topNames = topK.map { it.name }
        // 两条支路分量求和：与 score 总量对照，核对权重分解没有漏项。
        val capacityPartTotal = entries.sumOf { it.capacityPart }
        val massPartTotal = entries.sumOf { it.massPart }
        val dominantItem = entries.firstOrNull()?.name ?: ""
        val leastItem = entries.lastOrNull()?.name ?: ""
        val kFullyCovered = kActual == entries.size

        return AnvilWeightStats(
            mode = mode.name,
            kRequested = k,
            kActual = kActual,
            capacityWeight = alpha,
            massWeight = beta,
            entryCount = entries.size,
            totalEnergy = totalEnergy,
            maxEnergy = maxEnergy,
            minEnergy = minEnergy,
            averageEnergy = averageEnergy,
            entries = entries,
            topK = topK,
            topNames = topNames,
            energySpread = energySpread,
            scoreMax = scoreMax,
            scoreMin = scoreMin,
            capacityDominant = capacityDominant,
            totalNormMass = totalNormMass,
            totalNormCapacity = totalNormCapacity,
            capacityPartTotal = capacityPartTotal,
            massPartTotal = massPartTotal,
            dominantItem = dominantItem,
            leastItem = leastItem,
            kFullyCovered = kFullyCovered,
            scoreGap = scoreGap,
            errorCode = 0
        )
    }
}
