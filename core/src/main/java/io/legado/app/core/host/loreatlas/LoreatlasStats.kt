package io.legado.app.core.host.loreatlas

import kotlin.math.max

/**
 * 人物志索引统计只读快照（供壳层接线观测打点，不参与索引判定）。
 *
 * @property probes 发起的索引次数（含非法入参）。
 * @property emitted 累计发出的条目数。
 * @property collisions 涉及重名碰撞的词条数。
 * @property misses 未出条目或入参非法的次数。
 * @property lastMs 最近一次索引时刻（入参透传，不读系统钟）。
 */
data class AtlasSnapshot(
    val probes: Int,
    val emitted: Int,
    val collisions: Int,
    val misses: Int,
    val lastMs: Long,
)

/**
 * 索引累计计数器（不可变；bump 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[emitted] = 条目数逐次累加；[collisions] = 重名碰撞词条数；
 * [misses] = 空结果或非法入参；[lastMs] = 最近一次入参时刻。
 */
class LoreatlasStats(
    val probes: Int = 0,
    val emitted: Int = 0,
    val collisions: Int = 0,
    val misses: Int = 0,
    val lastMs: Long = 0L,
) {

    /** 记录一次索引调用，时刻记为 [nowMs]。 */
    fun bumpProbe(nowMs: Long): LoreatlasStats = LoreatlasStats(probes + 1, emitted, collisions, misses, nowMs)

    /** 记录一次命中：条目 [entryCount] 条计入 emitted。 */
    fun bumpHit(entryCount: Int): LoreatlasStats = LoreatlasStats(probes, emitted + entryCount, collisions, misses, lastMs)

    /** 记录一次重名碰撞词条 [collisionCount] 个。 */
    fun bumpCollision(collisionCount: Int): LoreatlasStats =
        LoreatlasStats(probes, emitted, collisions + collisionCount, misses, lastMs)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): LoreatlasStats = LoreatlasStats(probes, emitted, collisions, misses + 1, lastMs)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: LoreatlasStats): LoreatlasStats = LoreatlasStats(
        probes = probes + other.probes,
        emitted = emitted + other.emitted,
        collisions = collisions + other.collisions,
        misses = misses + other.misses,
        lastMs = max(lastMs, other.lastMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): AtlasSnapshot = AtlasSnapshot(probes, emitted, collisions, misses, lastMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LoreatlasStats = LoreatlasStats()
    }
}
