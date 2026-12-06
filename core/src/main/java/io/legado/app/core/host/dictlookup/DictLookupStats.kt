package io.legado.app.core.host.dictlookup

/**
 * 查词统计只读快照（供后续壳层接线观测打点，不参与匹配与历史判定）。
 *
 * @property lookups 发起的查词次数（空词不计数）。
 * @property hits 命中次数（结果非空）。
 * @property misses 未命中次数（结果为空）。
 */
data class DictStatsSnapshot(
    val lookups: Int,
    val hits: Int,
    val misses: Int,
)

/**
 * 查词累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[lookups] = 每一次有效查词；[hits] = 匹配出非空命中；[misses] = 池内无匹配。
 * 命中率 = hits / lookups；零查询时按约定返回 0f，避免除零。
 */
class DictLookupStats(
    val lookups: Int = 0,
    val hits: Int = 0,
    val misses: Int = 0,
) {

    /** 记录一次有效查词。 */
    fun bumpLookup(): DictLookupStats = DictLookupStats(lookups + 1, hits, misses)

    /** 记录一次命中（伴随一次查词）。 */
    fun bumpHit(): DictLookupStats = DictLookupStats(lookups + 1, hits + 1, misses)

    /** 记录一次未命中（伴随一次查词）。 */
    fun bumpMiss(): DictLookupStats = DictLookupStats(lookups + 1, hits, misses + 1)

    /** 命中率：零查询返回 0f；否则 hits / lookups。 */
    fun hitRate(): Float = if (lookups == 0) 0f else hits.toFloat() / lookups.toFloat()

    /**
     * 合并两个计数器：逐字段相加。结合律成立——
     * `merge(a, merge(b, c))` 与 `merge(merge(a, b), c)` 各字段求和结果相同；
     * [Empty] 为单位元：`merge(Empty, a) == a`。
     */
    fun merge(other: DictLookupStats): DictLookupStats = DictLookupStats(
        lookups = lookups + other.lookups,
        hits = hits + other.hits,
        misses = misses + other.misses,
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): DictStatsSnapshot = DictStatsSnapshot(lookups, hits, misses)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DictLookupStats = DictLookupStats()
    }
}
