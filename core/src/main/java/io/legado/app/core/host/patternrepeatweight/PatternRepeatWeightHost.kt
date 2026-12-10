package io.legado.app.core.host.patternrepeatweight

/**
 * 排序结果外壳：entries 恒为列表，空榜返回空列表，不放 null。
 */
data class RankOutcome(
    val code: Int,
    val message: String,
    val scheme: WeightScheme,
    val entries: List<RankEntry>,
    val invalidCount: Int
)

/**
 * 双权重排序入口。
 *
 * 归一化口径：
 * - 花纹重复率本身落在 [0,1]，直接作为归一化值；越界值钳到边界并计入 invalid；
 * - 工时按批次最大工时归一：hoursNorm = 工时 / 批次最大工时；批次最大工时为 0 时
 *   全部记 0，避免除零。
 *
 * 得分：score = wRepeat × 重复率 + wWork × 归一化工时；
 * 贡献分解与得分同源，repeatContrib 与 workContrib 相加即 score，便于逐条对账。
 *
 * 稳定性：并列时按 id 升序兜底，同一份输入每次排序结果一致（幂等）。
 */
class PatternRepeatWeightHost {

    /**
     * 生成排序榜。
     *
     * @param items 待排锦品
     * @param topK 取前 K 条；K <= 0 视为取全部，K 超出条目数也取全部
     * @param scheme 权重方案，默认均衡
     */
    fun rank(
        items: List<WeightItem>,
        topK: Int = items.size,
        scheme: WeightScheme = WeightScheme.BALANCED
    ): RankOutcome {
        if (items.isEmpty()) {
            return RankOutcome(WeightCode.ERR_EMPTY, "空榜", scheme, WEIGHT_EMPTY_RANK, 0)
        }

        var invalidCount = 0
        val cleaned = items.map { item ->
            var dirty = false
            val repeat = when {
                item.repeatRate.isNaN() -> { dirty = true; REPEAT_MIN }
                item.repeatRate < REPEAT_MIN -> { dirty = true; REPEAT_MIN }
                item.repeatRate > REPEAT_MAX -> { dirty = true; REPEAT_MAX }
                else -> item.repeatRate
            }
            val hours = when {
                !item.workHours.isFinite() -> { dirty = true; 0.0 }
                item.workHours < 0.0 -> { dirty = true; 0.0 }
                else -> item.workHours
            }
            if (dirty) invalidCount += 1
            WeightItem(item.id, repeat, hours)
        }

        val maxHours = cleaned.maxByOrNull { it.workHours }?.workHours ?: 0.0

        val scored = cleaned.map { item ->
            val hoursNorm = if (maxHours > 0.0) item.workHours / maxHours else 0.0
            val repeatContrib = scheme.wRepeat * item.repeatRate
            val workContrib = scheme.wWork * hoursNorm
            val score = repeatContrib + workContrib
            ScoredItem(item.id, repeatContrib, workContrib, score)
        }

        val sorted = scored.sortedWith(
            compareByDescending<ScoredItem> { it.score }.thenBy { it.id }
        )
        val limit = when {
            topK <= 0 -> sorted.size
            topK > sorted.size -> sorted.size
            else -> topK
        }
        val entries = sorted.take(limit).mapIndexed { index, item ->
            RankEntry(
                id = item.id,
                rank = index + 1,
                repeatContrib = item.repeatContrib,
                workContrib = item.workContrib,
                score = item.score
            )
        }
        return RankOutcome(WeightCode.OK, "ok", scheme, entries, invalidCount)
    }

    /** 两套方案对同一批条目各排一遍，返回均衡榜与花纹优先榜，供对比 */
    fun compareSchemes(items: List<WeightItem>, topK: Int): Map<WeightScheme, RankOutcome> {
        return WeightScheme.entries.associateWith { scheme -> rank(items, topK, scheme) }
    }

    /** 批次最大工时；空批次记 0 */
    fun batchMaxHours(items: List<WeightItem>): Double =
        items.maxByOrNull { it.workHours }?.workHours ?: 0.0

    /** 重复率是否落在合法区间 [0,1] 且非脏值 */
    fun repeatRateValid(item: WeightItem): Boolean =
        !item.repeatRate.isNaN() && item.repeatRate in REPEAT_MIN..REPEAT_MAX

    /** 工时是否非负且非脏值 */
    fun hoursValid(item: WeightItem): Boolean =
        item.workHours.isFinite() && item.workHours >= 0.0

    /** 得分高于阈值的条目；阈值外不参与头部展示，空榜返回空列表 */
    fun entriesAboveThreshold(outcome: RankOutcome, threshold: Double): List<RankEntry> =
        outcome.entries.filter { it.score >= threshold }

    /** 按方案代号取方案；代号未登记回落均衡方案，避免上层传错串榜 */
    fun schemeByCode(code: String): WeightScheme =
        WeightScheme.entries.firstOrNull { it.code == code } ?: WeightScheme.BALANCED

    /** 无效条目 id 列表：重复率或工时任一不合法即列入，供上层追溯脏数据 */
    fun invalidItemIds(items: List<WeightItem>): List<String> =
        items.filter { !repeatRateValid(it) || !hoursValid(it) }.map { it.id }

    /** 条目是否整体可入榜：重复率与工时均合法 */
    fun itemUsable(item: WeightItem): Boolean = repeatRateValid(item) && hoursValid(item)

    /** 榜内条目 id 列表，按名次顺序返回 */
    fun rankedIds(outcome: RankOutcome): List<String> =
        outcome.entries.map { it.id }

    /** 批次中可直接入榜的条目数；脏条目先钳制再入榜，此处统计原始合法性 */
    fun usableCount(items: List<WeightItem>): Int =
        items.count { itemUsable(it) }

    /** 可切权重方案数；与模型层 SCHEME_COUNT 同源 */
    fun schemeCount(): Int = SCHEME_COUNT

    private data class ScoredItem(
        val id: String,
        val repeatContrib: Double,
        val workContrib: Double,
        val score: Double
    )
}
