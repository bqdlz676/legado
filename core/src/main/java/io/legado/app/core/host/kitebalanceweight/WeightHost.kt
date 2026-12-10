package io.legado.app.core.host.kitebalanceweight

/**
 * 双权重排序执行层。
 *
 * 打分口径：
 * 1. 批内归一化：面积、工时分别除以批内最大值，压到 0–1；最大值为 0 或缺省时归一化记 0。
 * 2. 加权得分 = 面积权重 × 面积归一 + 工时权重 × 工时归一。
 * 3. 贡献占比 = 该段得分 / 总分；总分为 0 时两段占比都记 0，杜绝除零。
 *
 * 排序口径：总分降序；并列时先比面积归一高者，再按编号升序，保证同批重复排序结果确定。
 */
class WeightHost {

    /**
     * 全量排序并截取 TopK。
     * 为什么归一化、加权与并列兜底收口在本方法：批内对照值只在此处算一遍，外部不就地改指标，
     * 保证同一批记录重复排序名次与分组一致，空批回确定空结果而不留半成品条目。
     * @param records 纸鸢记录批；空批返回空结果。
     * @param scheme 权重方案。
     * @param topK 前列条数；小于等于 0 时 TopK 为空，全量仍正常给出。
     */
    fun rank(records: List<KiteRecord>, scheme: WeightScheme, topK: Int): RankResult {
        if (records.isEmpty()) return RankResult.empty(scheme)

        val maxArea = records.maxOf { safe(it.areaM2) }
        val maxHours = records.maxOf { safe(it.workHours) }

        val ranked = records.map { record ->
            val breakdown = breakdownOf(record, scheme, maxArea, maxHours)
            RankedEntry(record = record, breakdown = breakdown, rank = 0)
        }.sortedWith(
            compareByDescending<RankedEntry> { it.breakdown.score }
                .thenByDescending { it.breakdown.areaNorm }
                .thenBy { it.record.id }
        )

        val withRank = ranked.mapIndexed { index, entry ->
            entry.copy(rank = index + 1)
        }

        val k = topK.coerceAtLeast(0).coerceAtMost(withRank.size)
        val top = if (k == 0) emptyList() else withRank.subList(0, k)
        return RankResult(
            scheme = scheme,
            entries = withRank,
            topK = top,
            total = withRank.size
        )
    }

    /** 便捷重载：默认取全量为 TopK。 */
    fun rankAll(records: List<KiteRecord>, scheme: WeightScheme): RankResult {
        return rank(records, scheme, records.size)
    }

    /**
     * 单条贡献分解。
     * 归一化分母为批内最大值；分母不大于 0 时归一化记 0，保证不除零。
     */
    fun breakdownOf(record: KiteRecord, scheme: WeightScheme, maxArea: Double, maxHours: Double): ScoreBreakdown {
        val areaNorm = normalize(safe(record.areaM2), maxArea)
        val hourNorm = normalize(safe(record.workHours), maxHours)
        val areaContrib = scheme.areaWeight * areaNorm
        val hourContrib = scheme.hourWeight * hourNorm
        val score = areaContrib + hourContrib
        if (score <= 0.0) return ScoreBreakdown.zero().copy(areaNorm = areaNorm, hourNorm = hourNorm)
        return ScoreBreakdown(
            areaNorm = areaNorm,
            hourNorm = hourNorm,
            areaContrib = areaContrib,
            hourContrib = hourContrib,
            areaShare = areaContrib / score,
            hourShare = hourContrib / score,
            score = score
        )
    }

    /** 两套权重方案清单，供上层切换；顺序固定为均衡、面积优先。 */
    fun schemes(): List<WeightScheme> = WeightScheme.values().toList()

    /** 方案权重和自检：合法方案两项权重之和应为 1。 */
    fun weightSum(scheme: WeightScheme): Double = scheme.areaWeight + scheme.hourWeight

    /**
     * 两条记录谁排前：纯对照判断，不改排序口径。
     * 并列时与 [rank] 同口径：先面积归一，再编号。
     */
    fun precedes(a: KiteRecord, b: KiteRecord, scheme: WeightScheme): Boolean {
        val ba = breakdownOf(a, scheme, safe(a.areaM2).coerceAtLeast(safe(b.areaM2)), safe(a.workHours).coerceAtLeast(safe(b.workHours)))
        val bb = breakdownOf(b, scheme, safe(a.areaM2).coerceAtLeast(safe(b.areaM2)), safe(a.workHours).coerceAtLeast(safe(b.workHours)))
        return when {
            ba.score != bb.score -> ba.score > bb.score
            ba.areaNorm != bb.areaNorm -> ba.areaNorm > bb.areaNorm
            else -> a.id < b.id
        }
    }

    /** 归一化：值 / 上限；上限非正或值为 NaN 时回 0。 */
    private fun normalize(value: Double, max: Double): Double {
        if (max <= 0.0 || !value.isFinite()) return 0.0
        return value / max
    }

    /** 入参清洗：NaN 记 0，负数记 0；指标口径只接受非负。 */
    private fun safe(value: Double): Double {
        if (!value.isFinite() || value < 0.0) return 0.0
        return value
    }

    /** 方案标签直取；供注记层打印当前权重口径。 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.label

    /**
     * 单条速算得分：以本条自身面积、工时为对照上限，归一化恒为 1，
     * 得分等于两权重之和；只用于单条自检，不参与批内排序。
     */
    fun selfScore(record: KiteRecord, scheme: WeightScheme): Double {
        val b = breakdownOf(record, scheme, safe(record.areaM2), safe(record.workHours))
        return b.score
    }

    /** 取榜首条目；空批回 null 由调用方兜底。 */
    fun topEntry(result: RankResult): RankedEntry? = result.entries.firstOrNull()

    /** 榜上次序编号清单：按名次给出编号，供结果回查。 */
    fun orderedIds(result: RankResult): List<String> = result.entries.map { it.record.id }

    /** 批内面积最大值；全空或全零回 0。 */
    fun maxArea(records: List<KiteRecord>): Double = records.maxOfOrNull { safe(it.areaM2) } ?: 0.0

    /** 批内工时最大值；全空或全零回 0。 */
    fun maxHours(records: List<KiteRecord>): Double = records.maxOfOrNull { safe(it.workHours) } ?: 0.0

    /** 单条工艺摘要：编号、面积、工时拼成中文注记，不改打分口径。 */
    fun describe(record: KiteRecord): String {
        return "编号${record.id}：受风${"%.2f".format(record.areaM2)}平方米，工时${"%.1f".format(record.workHours)}小时"
    }

    /** 批内面积与工时的最大对照值成对返回，便于分解时复核归一化分母。 */
    fun maxPair(records: List<KiteRecord>): Pair<Double, Double> = maxArea(records) to maxHours(records)

    /** 方案数量：当前内置两套，清单扩展时这里跟着变。 */
    fun schemeCount(): Int = schemes().size

    /** 编号是否唯一：重复编号会让并列兜底不稳定，预检时调用。 */
    fun hasUniqueIds(records: List<KiteRecord>): Boolean {
        return records.size == records.map { it.id }.toSet().size
    }
}
