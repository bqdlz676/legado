package io.legado.app.core.host.relicmerge

/**
 * 归并统计只读快照（供壳层接线观测打点，不参与归并判定）。
 *
 * @property merges 发起的归并次数（含非法入参）。
 * @property emitted 累计发出的器物组数。
 * @property misses 未出组或入参非法的次数。
 */
data class RelicmergeSnapshot(
    val merges: Int,
    val emitted: Int,
    val misses: Int,
)

/**
 * 归并累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[merges] = 每一次有效调用；[emitted] = 器物组数逐次累加；[misses] = 空结果或非法入参。
 */
class RelicmergeStats(
    val merges: Int = 0,
    val emitted: Int = 0,
    val misses: Int = 0,
) {

    /** 记录一次归并调用。 */
    fun bumpMerge(): RelicmergeStats = RelicmergeStats(merges + 1, emitted, misses)

    /** 记录一次命中：器物组 [count] 条计入 emitted。 */
    fun bumpHit(count: Int): RelicmergeStats = RelicmergeStats(merges, emitted + count, misses)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): RelicmergeStats = RelicmergeStats(merges, emitted, misses + 1)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: RelicmergeStats): RelicmergeStats = RelicmergeStats(
        merges = merges + other.merges,
        emitted = emitted + other.emitted,
        misses = misses + other.misses,
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): RelicmergeSnapshot = RelicmergeSnapshot(merges, emitted, misses)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RelicmergeStats = RelicmergeStats()
    }
}
