package io.legado.app.core.host.dicfuzzy

/**
 * 模糊匹配统计只读快照（供壳层接线观测打点，不参与匹配判定）。
 *
 * @property queries 发起的查询次数（含空查询）。
 * @property matched 累计入选条数。
 * @property rejected 因距离超阈未入选的条数。
 */
data class DicfuzzySnapshot(
    val queries: Int,
    val matched: Int,
    val rejected: Int,
)

/**
 * 模糊匹配累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[queries] = 每一次有效调用；[matched] = 入选逐条累加；[rejected] = 超阈淘汰逐条累加。
 */
class DicfuzzyStats(
    val queries: Int = 0,
    val matched: Int = 0,
    val rejected: Int = 0,
) {

    /** 记录一次查询调用。 */
    fun bumpQuery(): DicfuzzyStats = DicfuzzyStats(queries + 1, matched, rejected)

    /** 记录 [count] 条入选。 */
    fun bumpMatched(count: Int): DicfuzzyStats = DicfuzzyStats(queries, matched + count, rejected)

    /** 记录 [count] 条超阈淘汰。 */
    fun bumpRejected(count: Int): DicfuzzyStats = DicfuzzyStats(queries, matched, rejected + count)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: DicfuzzyStats): DicfuzzyStats = DicfuzzyStats(
        queries = queries + other.queries,
        matched = matched + other.matched,
        rejected = rejected + other.rejected,
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): DicfuzzySnapshot = DicfuzzySnapshot(queries, matched, rejected)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DicfuzzyStats = DicfuzzyStats()
    }
}
