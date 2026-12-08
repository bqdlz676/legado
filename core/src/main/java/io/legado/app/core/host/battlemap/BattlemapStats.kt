package io.legado.app.core.host.battlemap

import kotlin.math.max

/**
 * 行军路径统计只读快照（供壳层接线观测打点，不参与路径判定）。
 *
 * @property probes 发起的路径演算次数（含非法入参与空批次）。
 * @property routed 成功求出路径的次数。
 * @property misses 断链、无点位或入参非法的次数。
 * @property lastProbeMs 最近一次演算的调用时刻（外部入参，宿主不取系统钟）。
 */
data class BattlemapSnapshot(
    val probes: Int,
    val routed: Int,
    val misses: Int,
    val lastProbeMs: Long,
)

/**
 * 路径累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[routed] = 成功收口的路径次数；[misses] = 断链或非法入参。
 */
class BattlemapStats(
    val probes: Int = 0,
    val routed: Int = 0,
    val misses: Int = 0,
    val lastProbeMs: Long = 0L,
) {

    /** 记录一次演算调用，刷新调用时刻。 */
    fun bumpProbe(nowMs: Long): BattlemapStats = BattlemapStats(probes + 1, routed, misses, nowMs)

    /** 记录一次成功收口。 */
    fun bumpHit(): BattlemapStats = BattlemapStats(probes, routed + 1, misses, lastProbeMs)

    /** 记录一次断链、空结果或非法入参。 */
    fun bumpMiss(): BattlemapStats = BattlemapStats(probes, routed, misses + 1, lastProbeMs)

    /** 合并两个计数器：逐字段相加，时刻取较晚者；[Empty] 为单位元。 */
    fun merge(other: BattlemapStats): BattlemapStats = BattlemapStats(
        probes = probes + other.probes,
        routed = routed + other.routed,
        misses = misses + other.misses,
        lastProbeMs = max(lastProbeMs, other.lastProbeMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): BattlemapSnapshot = BattlemapSnapshot(probes, routed, misses, lastProbeMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BattlemapStats = BattlemapStats()
    }
}
