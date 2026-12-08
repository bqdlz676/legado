package io.legado.app.core.host.battlescan

import kotlin.math.max

/**
 * 态势扫描统计只读快照（供壳层接线观测打点，不参与交战判定）。
 *
 * @property probes 发起的扫描次数（含非法入参与空批次）。
 * @property engagements 累计发出的交战条数。
 * @property misses 无交战或入参非法的次数。
 * @property lastProbeMs 最近一次扫描的调用时刻（外部入参，宿主不取系统钟）。
 */
data class BattlescanSnapshot(
    val probes: Int,
    val engagements: Int,
    val misses: Int,
    val lastProbeMs: Long,
)

/**
 * 扫描累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[engagements] = 交战条数逐次累加；[misses] = 空结果或非法入参。
 */
class BattlescanStats(
    val probes: Int = 0,
    val engagements: Int = 0,
    val misses: Int = 0,
    val lastProbeMs: Long = 0L,
) {

    /** 记录一次扫描调用，刷新调用时刻。 */
    fun bumpProbe(nowMs: Long): BattlescanStats = BattlescanStats(probes + 1, engagements, misses, nowMs)

    /** 记录一次命中：交战 [count] 条计入 engagements。 */
    fun bumpHit(count: Int): BattlescanStats = BattlescanStats(probes, engagements + count, misses, lastProbeMs)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): BattlescanStats = BattlescanStats(probes, engagements, misses + 1, lastProbeMs)

    /** 合并两个计数器：逐字段相加，时刻取较晚者；[Empty] 为单位元。 */
    fun merge(other: BattlescanStats): BattlescanStats = BattlescanStats(
        probes = probes + other.probes,
        engagements = engagements + other.engagements,
        misses = misses + other.misses,
        lastProbeMs = max(lastProbeMs, other.lastProbeMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): BattlescanSnapshot = BattlescanSnapshot(probes, engagements, misses, lastProbeMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BattlescanStats = BattlescanStats()
    }
}
