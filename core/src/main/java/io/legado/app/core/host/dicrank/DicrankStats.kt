package io.legado.app.core.host.dicrank

/**
 * 候选排序统计只读快照（供壳层接线观测打点，不参与打分判定）。
 *
 * @property submitted 累计提交的候选条数。
 * @property ranked 累计进入结果表的条数。
 * @property dropped 因超出返回上限被截掉的条数。
 */
data class DicrankSnapshot(
    val submitted: Int,
    val ranked: Int,
    val dropped: Int,
)

/**
 * 排位累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[submitted] = 提交逐条累加；[ranked] = 入结果表逐条累加；[dropped] = 超上限截断逐条累加。
 */
class DicrankStats(
    val submitted: Int = 0,
    val ranked: Int = 0,
    val dropped: Int = 0,
) {

    /** 记录 [count] 条提交。 */
    fun bumpSubmitted(count: Int): DicrankStats = DicrankStats(submitted + count, ranked, dropped)

    /** 记录 [count] 条入榜。 */
    fun bumpRanked(count: Int): DicrankStats = DicrankStats(submitted, ranked + count, dropped)

    /** 记录 [count] 条截断。 */
    fun bumpDropped(count: Int): DicrankStats = DicrankStats(submitted, ranked, dropped + count)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: DicrankStats): DicrankStats = DicrankStats(
        submitted = submitted + other.submitted,
        ranked = ranked + other.ranked,
        dropped = dropped + other.dropped,
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): DicrankSnapshot = DicrankSnapshot(submitted, ranked, dropped)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DicrankStats = DicrankStats()
    }
}
