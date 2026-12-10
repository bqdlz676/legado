package io.legado.app.core.host.loremerge

import kotlin.math.max

/**
 * 交叉引用合并统计只读快照（供壳层接线观测打点，不参与合并判定）。
 *
 * @property probes 发起的合并次数（含非法入参）。
 * @property emitted 累计发出的事件组数。
 * @property conflicts 存在字段冲突的事件组数。
 * @property misses 未出组或入参非法的次数。
 * @property lastMs 最近一次合并时刻（入参透传，不读系统钟）。
 */
data class MergeSnapshot(
    val probes: Int,
    val emitted: Int,
    val conflicts: Int,
    val misses: Int,
    val lastMs: Long,
)

/**
 * 合并累计计数器（不可变；bump 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[emitted] = 事件组数逐次累加；[conflicts] = 冲突组数；
 * [misses] = 空结果或非法入参；[lastMs] = 最近一次入参时刻。
 */
class LoremergeStats(
    val probes: Int = 0,
    val emitted: Int = 0,
    val conflicts: Int = 0,
    val misses: Int = 0,
    val lastMs: Long = 0L,
) {

    /** 记录一次合并调用，时刻记为 [nowMs]。 */
    fun bumpProbe(nowMs: Long): LoremergeStats =
        LoremergeStats(probes + 1, emitted, conflicts, misses, nowMs)

    /** 记录一次命中：事件组 [groupCount] 个计入 emitted。 */
    fun bumpHit(groupCount: Int): LoremergeStats =
        LoremergeStats(probes, emitted + groupCount, conflicts, misses, lastMs)

    /** 记录一次冲突：冲突组 [conflictCount] 个。 */
    fun bumpConflict(conflictCount: Int): LoremergeStats =
        LoremergeStats(probes, emitted, conflicts + conflictCount, misses, lastMs)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): LoremergeStats = LoremergeStats(probes, emitted, conflicts, misses + 1, lastMs)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: LoremergeStats): LoremergeStats = LoremergeStats(
        probes = probes + other.probes,
        emitted = emitted + other.emitted,
        conflicts = conflicts + other.conflicts,
        misses = misses + other.misses,
        lastMs = max(lastMs, other.lastMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): MergeSnapshot = MergeSnapshot(probes, emitted, conflicts, misses, lastMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LoremergeStats = LoremergeStats()
    }
}
