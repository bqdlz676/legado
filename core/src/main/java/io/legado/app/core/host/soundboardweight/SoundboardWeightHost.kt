package io.legado.app.core.host.soundboardweight


/**
 * 琴器排序主机：共鸣容积与漆灰工时双权重打分，输出 TopK 与逐条贡献分解。
 * 分层理由：Model 管条目与四态，Host 管校验顺序、归一化、打分与名次，Stats 只读快照。
 * 纯 JVM：无平台依赖与协程，时间由 nowMs 入参携带，不读系统时钟。
 */
class SoundboardWeightHost {

    /** 依据模型输入排序分解，返回四态之一；非法入参以错误码收口。 */
    fun resolve(model: SoundboardWeightModel): SoundboardWeightState {
        val items = model.items

        // 空序列先拦截：没有条目，最大值归一与 TopK 都无从建立。
        if (items.isEmpty()) {
            val stats = SoundboardWeightStats.Empty.copy(errorCode = SoundboardWeightStats.CODE_EMPTY)
            return SoundboardWeightState.Empty("条目序列为空：无可排序对象")
        }

        // K 校验：非正条数没有截取意义，先于条目字段拦下。
        if (model.k <= 0) {
            val stats = SoundboardWeightStats.Empty.copy(errorCode = SoundboardWeightStats.CODE_INVALID_K)
            return SoundboardWeightState.Failed(stats, "TopK 条数必须为正：k=${model.k}")
        }

        // 非有限值扫描：NaN 与无穷会污染归一化与求和，先整段拦下并给出错误码。
        for (item in items) {
            if (!item.resonanceVolumeCm3.isFinite() || !item.lacquerHours.isFinite()) {
                val stats = SoundboardWeightStats.Empty.copy(errorCode = SoundboardWeightStats.CODE_NONFINITE)
                return SoundboardWeightState.Failed(stats, "字段含非有限值：name=${item.name}")
            }
        }

        // 负值扫描：容积、工时均不为负，否则排序无工艺意义。
        for (item in items) {
            if (item.resonanceVolumeCm3 < 0.0 || item.lacquerHours < 0.0) {
                val stats = SoundboardWeightStats.Empty.copy(errorCode = SoundboardWeightStats.CODE_NEGATIVE)
                return SoundboardWeightState.Failed(stats, "字段出现负值：name=${item.name}")
            }
        }

        val stats = compute(items, model.mode, model.k)

        // K 大于条目数：不是数据错误，只是 TopK 凑不齐，走降级态并回传全量。
        return if (model.k > items.size) {
            SoundboardWeightState.Degraded(stats, "TopK 请求 ${model.k} 条，实有 ${items.size} 条，已回传全量")
        } else {
            SoundboardWeightState.Ready(stats)
        }
    }

    /** 两套权重系数：均衡 0.5 / 0.5，共鸣优先 0.7 / 0.3，系数和恒为 1。 */
    private fun weights(mode: SoundboardWeightMode): Pair<Double, Double> = when (mode) {
        SoundboardWeightMode.BALANCED -> SoundboardWeightStats.ALPHA_BALANCED to SoundboardWeightStats.BETA_BALANCED
        SoundboardWeightMode.RESONANCE_FIRST -> SoundboardWeightStats.ALPHA_RESONANCE_FIRST to SoundboardWeightStats.BETA_RESONANCE_FIRST
    }

    /** 模式中文标签：展示层直读，不把枚举名散到界面文案里。 */
    fun modeLabel(mode: SoundboardWeightMode): String = when (mode) {
        SoundboardWeightMode.BALANCED -> "均衡"
        SoundboardWeightMode.RESONANCE_FIRST -> "共鸣优先"
    }

    /** 按名查名次：未命中返回 -1，不回传 null，调用方按 -1 判缺。 */
    fun rankOf(stats: SoundboardWeightStats, name: String): Int {
        val match = stats.entries.firstOrNull { it.name == name }
        return match?.rank ?: -1
    }

    /** 按名次回查条目名：名次越界返回空串，展示层据此判缺，不取空对象。 */
    fun nameAtRank(stats: SoundboardWeightStats, rank: Int): String {
        val match = stats.entries.firstOrNull { it.rank == rank }
        return match?.name ?: ""
    }

    /** 批量排序：归一化、打分、分解、名次、TopK 与容积工时汇总一次算齐。 */
    private fun compute(
        items: List<SoundboardWeightItem>,
        mode: SoundboardWeightMode,
        k: Int
    ): SoundboardWeightStats {
        // 先取本批最大值：归一化基准只看本批，不引外部阈值，换一批数据口径仍自洽。
        val maxVolume = items.maxOf { it.resonanceVolumeCm3 }
        val maxHours = items.maxOf { it.lacquerHours }
        val (alpha, beta) = weights(mode)

        val totalVolume = items.sumOf { it.resonanceVolumeCm3 }
        val totalHours = items.sumOf { it.lacquerHours }

        // 逐条算归一化与两条支路：最大值为 0 时分母记 1，归一值落 0，不产生 NaN。
        val raw = items.map { item ->
            val normVolume = if (maxVolume > 0.0) item.resonanceVolumeCm3 / maxVolume else 0.0
            val normHours = if (maxHours > 0.0) item.lacquerHours / maxHours else 0.0
            val resonancePart = alpha * normVolume
            val hoursPart = beta * normHours
            val score = resonancePart + hoursPart
            val volumeShare = if (totalVolume > 0.0) item.resonanceVolumeCm3 / totalVolume else 0.0
            val hoursShare = if (totalHours > 0.0) item.lacquerHours / totalHours else 0.0
            // score 内支路占比：score 为 0（两项归一全零）时记零，防除零。
            val resonanceShare = if (score > 0.0) resonancePart / score else 0.0
            val hoursShareOfScore = if (score > 0.0) hoursPart / score else 0.0
            val entry = SoundboardWeightEntry(
                name = item.name,
                volume = item.resonanceVolumeCm3,
                hours = item.lacquerHours,
                normVolume = normVolume,
                normHours = normHours,
                resonancePart = resonancePart,
                hoursPart = hoursPart,
                score = score,
                rank = 0,
                volumeShare = volumeShare,
                hoursShare = hoursShare,
                resonanceShareOfScore = resonanceShare,
                hoursShareOfScore = hoursShareOfScore
            )
            entry
        }

        // 降序排名：sortedByDescending 为稳定排序，同 score 保持原送入顺序。
        val ordered = raw.sortedByDescending { it.score }
        val entries = ordered.mapIndexed { index, entry -> entry.copy(rank = index + 1) }

        // TopK 截断：K 大于条目数时取全量，不补空条目。
        val kActual = minOf(k, entries.size)
        val topK = entries.take(kActual)

        val maxVolumeEntry = entries.maxOf { it.volume }
        val minVolumeEntry = entries.minOf { it.volume }
        val averageVolume = if (entries.isNotEmpty()) totalVolume / entries.size else 0.0
        val volumeSpread = maxVolumeEntry - minVolumeEntry
        val scoreMax = entries.maxOf { it.score }
        val scoreMin = entries.minOf { it.score }
        val scoreGap = scoreMax - scoreMin
        val resonanceDominant = alpha >= beta
        val topNames = topK.map { it.name }
        val resonancePartTotal = entries.sumOf { it.resonancePart }
        val hoursPartTotal = entries.sumOf { it.hoursPart }
        val dominantItem = entries.firstOrNull()?.name ?: ""
        val leastItem = entries.lastOrNull()?.name ?: ""
        val kFullyCovered = kActual == entries.size

        return SoundboardWeightStats(
            mode = mode.name,
            kRequested = k,
            kActual = kActual,
            resonanceWeight = alpha,
            hoursWeight = beta,
            entryCount = entries.size,
            totalVolume = totalVolume,
            totalHours = totalHours,
            maxVolume = maxVolumeEntry,
            minVolume = minVolumeEntry,
            averageVolume = averageVolume,
            entries = entries,
            topK = topK,
            topNames = topNames,
            volumeSpread = volumeSpread,
            scoreMax = scoreMax,
            scoreMin = scoreMin,
            resonanceDominant = resonanceDominant,
            resonancePartTotal = resonancePartTotal,
            hoursPartTotal = hoursPartTotal,
            dominantItem = dominantItem,
            leastItem = leastItem,
            kFullyCovered = kFullyCovered,
            scoreGap = scoreGap,
            errorCode = 0
        )
    }
}
