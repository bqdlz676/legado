package io.legado.app.core.host.battleloss

import kotlin.math.max

/**
 * 伤亡估算统计只读快照（供壳层接线观测打点，不参与胜负判定）。
 *
 * @property probes 发起的估算次数（含非法入参与空批次）。
 * @property resolved 成功给出胜负判定的次数。
 * @property misses 无兵力或入参非法的次数。
 * @property lastProbeMs 最近一次估算的调用时刻（外部入参，宿主不取系统钟）。
 */
data class BattlelossSnapshot(
    val probes: Int,
    val resolved: Int,
    val misses: Int,
    val lastProbeMs: Long,
)

/**
 * 估算累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[resolved] = 成功收口的估算次数；[misses] = 空结果或非法入参。
 */
class BattlelossStats(
    val probes: Int = 0,
    val resolved: Int = 0,
    val misses: Int = 0,
    val lastProbeMs: Long = 0L,
) {

    /** 记录一次估算调用，刷新调用时刻。 */
    fun bumpProbe(nowMs: Long): BattlelossStats = BattlelossStats(probes + 1, resolved, misses, nowMs)

    /** 记录一次成功收口。 */
    fun bumpHit(): BattlelossStats = BattlelossStats(probes, resolved + 1, misses, lastProbeMs)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): BattlelossStats = BattlelossStats(probes, resolved, misses + 1, lastProbeMs)

    /** 合并两个计数器：逐字段相加，时刻取较晚者；[Empty] 为单位元。 */
    fun merge(other: BattlelossStats): BattlelossStats = BattlelossStats(
        probes = probes + other.probes,
        resolved = resolved + other.resolved,
        misses = misses + other.misses,
        lastProbeMs = max(lastProbeMs, other.lastProbeMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): BattlelossSnapshot = BattlelossSnapshot(probes, resolved, misses, lastProbeMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BattlelossStats = BattlelossStats()
    }
}
