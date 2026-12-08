package io.legado.app.core.host.poundrateweight

/**
 * 双权重排序宿主：舂捣率越高越好，水利耗用越低越好，两套方案可切。
 *
 * 归一化口径：
 * 1. 舂捣率按条目集 min-max 拉到 [0,1]，max 即最优；
 * 2. 水利耗用先 min-max 再取反，得到省水效率 [0,1]，耗用最低即最优；
 * 3. 加权得分 = 舂捣权重 × 归一率 + 水利权重 × 省水效率；
 * 4. 贡献分解按两段原始贡献归一到占比，得分兜底为 0 时占比均分，避免除零。
 *
 * 条目为空、含 NaN/无穷或负值都返回对应状态，不抛异常；不做随机打乱，排序结果确定。
 */
class PoundRateWeightHost {

    /** 主入口：排序列表并取 TopK，k 自动夹到条目数与 1 之间。 */
    fun rank(
        items: List<PoundRateWeightItem>,
        scheme: PoundRateScheme,
        topK: Int
    ): PoundRateWeightState {
        if (items.isEmpty()) {
            return PoundRateWeightState.Empty
        }
        val bad = findInvalid(items)
        if (bad != PoundRateWeightCode.OK) {
            return PoundRateWeightState.Invalid(bad, bad.label)
        }
        val minRate = items.minOf { it.rate }
        val maxRate = items.maxOf { it.rate }
        val minUse = items.minOf { it.waterUse }
        val maxUse = items.maxOf { it.waterUse }

        val scored = items.map { item ->
            val normRate = normalize(item.rate, minRate, maxRate)
            val effWater = 1.0 - normalize(item.waterUse, minUse, maxUse)
            val ratePart = scheme.wRate * normRate
            val waterPart = scheme.wWater * effWater
            val score = ratePart + waterPart
            val shares = shareOf(ratePart, waterPart)
            RankedPoundRow(
                item = item,
                rank = 0,
                score = score,
                rateContribution = ratePart,
                waterContribution = waterPart,
                rateShare = shares.first,
                waterShare = shares.second
            )
        }

        // 同分按 id 升序兜底，保证同一份输入两次排序结果逐行一致。
        val ordered = scored.sortedWith(
            compareByDescending<RankedPoundRow> { it.score }.thenBy { it.item.id }
        )
        val k = topK.coerceIn(1, ordered.size)
        val rows = ordered.take(k).mapIndexed { index, row ->
            row.copy(rank = index + 1)
        }
        return PoundRateWeightState.Ready(scheme, rows)
    }

    /** 逐条体检：先非有限后负值，码值按先命中者返回。 */
    private fun findInvalid(items: List<PoundRateWeightItem>): PoundRateWeightCode {
        for (item in items) {
            if (!item.rate.isFinite() || !item.waterUse.isFinite()) {
                return PoundRateWeightCode.NOT_FINITE
            }
            if (item.rate < 0.0 || item.waterUse < 0.0) {
                return PoundRateWeightCode.NEGATIVE
            }
        }
        return PoundRateWeightCode.OK
    }

    /**
     * min-max 归一：区间为零时所有取值同等，归一结果取 1.0，避免除零。
     * 适用条件：入参已校验为有限非负。
     */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max == min) return 1.0
        return (value - min) / (max - min)
    }

    /** 占比分解：两段贡献和为 0 时均分 0.5/0.5，其余按原始贡献归一。 */
    private fun shareOf(ratePart: Double, waterPart: Double): Pair<Double, Double> {
        val total = ratePart + waterPart
        if (total == 0.0) return 0.5 to 0.5
        return ratePart / total to waterPart / total
    }

    /** 取某方案的舂捣权重，供上层核对方案口径。 */
    fun rateWeightOf(scheme: PoundRateScheme): Double = scheme.wRate

    /** 取某方案的水利权重，供上层核对方案口径。 */
    fun waterWeightOf(scheme: PoundRateScheme): Double = scheme.wWater

    /** 全量排序：TopK 取条目总数，等价于不截断。 */
    fun rankAll(items: List<PoundRateWeightItem>, scheme: PoundRateScheme): PoundRateWeightState =
        rank(items, scheme, items.size)

    /** 头名标识：Ready 取第一行 id，其余回空串，不返回 null。 */
    fun topId(state: PoundRateWeightState): String {
        return when (state) {
            is PoundRateWeightState.Ready -> state.rows.firstOrNull()?.item?.id ?: ""
            else -> ""
        }
    }

    /** 行均分：空列表回 0，避免除零。 */
    fun averageScore(rows: List<RankedPoundRow>): Double {
        if (rows.isEmpty()) return 0.0
        return rows.sumOf { it.score } / rows.size
    }

    /** 归约汇总：条数、头名、均分、方案名；非 Ready 落空汇总。 */
    fun summarize(state: PoundRateWeightState): PoundRateSummary {
        return when (state) {
            is PoundRateWeightState.Ready -> PoundRateSummary(
                count = state.rows.size,
                topId = state.rows.firstOrNull()?.item?.id ?: "",
                avgScore = averageScore(state.rows),
                schemeLabel = state.scheme.label
            )
            else -> PoundRateSummary(0, "", 0.0, "")
        }
    }

    /** 状态转快照：复用汇总口径，映射到 Stats 扁平形态。 */
    fun toStats(state: PoundRateWeightState): PoundRateWeightStats {
        val summary = summarize(state)
        return if (summary.count == 0) {
            PoundRateWeightStats.Empty
        } else {
            PoundRateWeightStats(
                count = summary.count,
                topId = summary.topId,
                schemeLabel = summary.schemeLabel,
                avgScore = summary.avgScore,
                isValid = true
            )
        }
    }

    /** 方案口径说明：把权重写成一句注记，供界面与注记层直出。 */
    fun schemeExplain(scheme: PoundRateScheme): String {
        return "${scheme.label}：舂捣权重 ${scheme.wRate}，水利权重 ${scheme.wWater}"
    }

    /** 全部可选方案：直读枚举清单，顺序固定。 */
    fun schemes(): List<PoundRateScheme> = PoundRateScheme.all()

    /** 名次行标识清单：按名次返回 id，供上层只看排序结果。 */
    fun rankedIds(rows: List<RankedPoundRow>): List<String> = rows.map { it.item.id }

    /** 一行两段贡献之和：即该行得分，单列便于核对分解是否闭合。 */
    fun totalContribution(row: RankedPoundRow): Double =
        row.rateContribution + row.waterContribution

    /** 舂捣段占比直取，封装字段名避免上层直接读占比字段。 */
    fun rateShareOf(row: RankedPoundRow): Double = row.rateShare

    /** 水利段占比直取。 */
    fun waterShareOf(row: RankedPoundRow): Double = row.waterShare

    /** 单行分解注记：id、得分与两段占比写成一行，供注记层直出。 */
    fun explainRow(row: RankedPoundRow): String {
        return "${row.item.id} 得分 ${row.score}，舂捣 ${row.rateShare}，水利 ${row.waterShare}"
    }

    /** 方案数量：固定两套，供上层渲染切换控件。 */
    fun schemeCount(): Int = PoundRateScheme.all().size

    /** 得分是否单调不降序：校验排序结果用，空表与单行视为成立。 */
    fun isDescending(rows: List<RankedPoundRow>): Boolean {
        for (i in 1 until rows.size) {
            if (rows[i - 1].score < rows[i].score) return false
        }
        return true
    }

    /** 条目总数：直读列表长度，空表为 0。 */
    fun itemsCount(items: List<PoundRateWeightItem>): Int = items.size

    /** 筛出可入算条目：非有限或负值剔除，保留顺序。 */
    fun validItems(items: List<PoundRateWeightItem>): List<PoundRateWeightItem> =
        items.filter { it.isUsable }

    /** 占比拆成一对：舂捣段在前、水利段在后，便于解构取用。 */
    fun splitShares(row: RankedPoundRow): Pair<Double, Double> =
        row.rateShare to row.waterShare

    /** TopK 夹紧：小于 1 取 1，大于条目数取条目数，杜绝截断出空或越界。 */
    fun clampTopK(requested: Int, size: Int): Int {
        if (size <= 0) return 0
        return requested.coerceIn(1, size)
    }

    /** 按方案名取方案：未命中回均衡方案，保证返回确定方案。 */
    fun schemeByLabel(label: String): PoundRateScheme =
        PoundRateScheme.all().firstOrNull { it.label == label } ?: PoundRateScheme.BALANCED

    /** 平均舂捣率：按名次行取原条目求均值，空表回 0。 */
    fun averageRate(rows: List<RankedPoundRow>): Double {
        if (rows.isEmpty()) return 0.0
        return rows.sumOf { it.item.rate } / rows.size
    }

    /** 平均水利耗用：空表回 0，供节水对比用。 */
    fun averageUse(rows: List<RankedPoundRow>): Double {
        if (rows.isEmpty()) return 0.0
        return rows.sumOf { it.item.waterUse } / rows.size
    }

    /** 取 Ready 名次行；非 Ready 回空表，保持返回非 null。 */
    fun rowsOf(state: PoundRateWeightState): List<RankedPoundRow> {
        return when (state) {
            is PoundRateWeightState.Ready -> state.rows
            else -> emptyList()
        }
    }

    /** 取采用方案名；非 Ready 回空串。 */
    fun schemeLabelOf(state: PoundRateWeightState): String {
        return when (state) {
            is PoundRateWeightState.Ready -> state.scheme.label
            else -> ""
        }
    }

    /** 按方案名排序：方案名未命中回均衡，TopK 复用夹紧口径。 */
    fun rankByLabel(
        items: List<PoundRateWeightItem>,
        schemeLabel: String,
        topK: Int
    ): PoundRateWeightState = rank(items, schemeByLabel(schemeLabel), topK)

    /** 舂捣率最高的条目 id：并列取先出现者；空表回空串。 */
    fun bestRateId(items: List<PoundRateWeightItem>): String {
        return items.maxByOrNull { it.rate }?.id ?: ""
    }

    /** 水利耗用最低的条目 id：并列取先出现者；空表回空串。 */
    fun lowestUseId(items: List<PoundRateWeightItem>): String {
        return items.minByOrNull { it.waterUse }?.id ?: ""
    }

    /** 名次行得分清单：按名次返回分值，供曲线层绘制。 */
    fun scoreSeries(rows: List<RankedPoundRow>): List<Double> = rows.map { it.score }

    /** 条目是否全可入算：逐条过 isUsable，空表视为不成立。 */
    fun allUsable(items: List<PoundRateWeightItem>): Boolean {
        if (items.isEmpty()) return false
        return items.all { it.isUsable }
    }

    /** 名次行数：直读列表长度。 */
    fun rankCount(rows: List<RankedPoundRow>): Int = rows.size

    /** 最高得分：空表回 0，不凑数。 */
    fun topScore(rows: List<RankedPoundRow>): Double {
        if (rows.isEmpty()) return 0.0
        return rows.maxOf { it.score }
    }

    /** 全部方案名清单：供切换控件枚举。 */
    fun schemeNames(): List<String> = schemes().map { it.label }

    /** 最低舂捣率：空表回 0。 */
    fun minRate(rows: List<RankedPoundRow>): Double {
        if (rows.isEmpty()) return 0.0
        return rows.minOf { it.item.rate }
    }

    /** 最高水利耗用：空表回 0。 */
    fun maxUse(rows: List<RankedPoundRow>): Double {
        if (rows.isEmpty()) return 0.0
        return rows.maxOf { it.item.waterUse }
    }
}
