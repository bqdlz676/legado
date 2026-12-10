package io.legado.app.core.host.loreindex

import kotlin.math.max

/**
 * 索引树统计只读快照（供壳层接线观测打点，不参与挂树判定）。
 *
 * @property probes 发起的挂树次数（含非法入参）。
 * @property emitted 累计建成的节点数。
 * @property slotted 落到空槽补齐的记录数。
 * @property misses 未出树或入参非法的次数。
 * @property lastMs 最近一次挂树时刻（入参透传，不读系统钟）。
 */
data class IndexSnapshot(
    val probes: Int,
    val emitted: Int,
    val slotted: Int,
    val misses: Int,
    val lastMs: Long,
)

/**
 * 挂树累计计数器（不可变；bump 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[emitted] = 节点数逐次累加；[slotted] = 缺级补空槽的记录数；
 * [misses] = 空结果或非法入参；[lastMs] = 最近一次入参时刻。
 */
class LoreindexStats(
    val probes: Int = 0,
    val emitted: Int = 0,
    val slotted: Int = 0,
    val misses: Int = 0,
    val lastMs: Long = 0L,
) {

    /** 记录一次挂树调用，时刻记为 [nowMs]。 */
    fun bumpProbe(nowMs: Long): LoreindexStats =
        LoreindexStats(probes + 1, emitted, slotted, misses, nowMs)

    /** 记录一次命中：节点 [nodeCount] 个计入 emitted。 */
    fun bumpHit(nodeCount: Int): LoreindexStats =
        LoreindexStats(probes, emitted + nodeCount, slotted, misses, lastMs)

    /** 记录一次缺级补空槽：补槽记录 [slotCount] 条。 */
    fun bumpSlot(slotCount: Int): LoreindexStats =
        LoreindexStats(probes, emitted, slotted + slotCount, misses, lastMs)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): LoreindexStats = LoreindexStats(probes, emitted, slotted, misses + 1, lastMs)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: LoreindexStats): LoreindexStats = LoreindexStats(
        probes = probes + other.probes,
        emitted = emitted + other.emitted,
        slotted = slotted + other.slotted,
        misses = misses + other.misses,
        lastMs = max(lastMs, other.lastMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): IndexSnapshot = IndexSnapshot(probes, emitted, slotted, misses, lastMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LoreindexStats = LoreindexStats()
    }
}
