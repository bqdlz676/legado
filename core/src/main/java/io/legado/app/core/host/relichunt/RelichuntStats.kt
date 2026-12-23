package io.legado.app.core.host.relichunt

/**
 * 查找统计只读快照（供壳层接线观测打点，不参与排序判定）。
 *
 * @property hunts 发起的查找次数（含非法入参）。
 * @property emitted 累计发出的候选条数。
 * @property misses 未取到候选或入参非法的次数。
 */
data class RelichuntSnapshot(
    val hunts: Int,
    val emitted: Int,
    val misses: Int,
)

/**
 * 查找累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[hunts] = 每一次有效调用；[emitted] = 候选条数逐次累加；[misses] = 空结果或非法入参。
 */
class RelichuntStats(
    val hunts: Int = 0,
    val emitted: Int = 0,
    val misses: Int = 0,
) {

    /** 记录一次查找调用。 */
    fun bumpHunt(): RelichuntStats = RelichuntStats(hunts + 1, emitted, misses)

    /** 记录一次命中：候选 [count] 条计入 emitted。 */
    fun bumpHit(count: Int): RelichuntStats = RelichuntStats(hunts, emitted + count, misses)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): RelichuntStats = RelichuntStats(hunts, emitted, misses + 1)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: RelichuntStats): RelichuntStats = RelichuntStats(
        hunts = hunts + other.hunts,
        emitted = emitted + other.emitted,
        misses = misses + other.misses,
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): RelichuntSnapshot = RelichuntSnapshot(hunts, emitted, misses)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RelichuntStats = RelichuntStats()
    }
}
