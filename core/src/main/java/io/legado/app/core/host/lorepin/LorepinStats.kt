package io.legado.app.core.host.lorepin

import kotlin.math.max

/**
 * 定位回源统计只读快照（供壳层接线观测打点，不参与回源判定）。
 *
 * @property probes 发起的回源次数（含非法入参）。
 * @property emitted 累计发出的命中条数。
 * @property ambiguous 命中落在多条条目上的歧义次数。
 * @property misses 未归属或入参非法的次数。
 * @property lastMs 最近一次回源时刻（入参透传，不读系统钟）。
 */
data class PinSnapshot(
    val probes: Int,
    val emitted: Int,
    val ambiguous: Int,
    val misses: Int,
    val lastMs: Long,
)

/**
 * 回源累计计数器（不可变；bump 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[emitted] = 命中条数逐次累加；[ambiguous] = 多次命中的次数；
 * [misses] = 未归属或非法入参；[lastMs] = 最近一次入参时刻。
 */
class LorepinStats(
    val probes: Int = 0,
    val emitted: Int = 0,
    val ambiguous: Int = 0,
    val misses: Int = 0,
    val lastMs: Long = 0L,
) {

    /** 记录一次回源调用，时刻记为 [nowMs]。 */
    fun bumpProbe(nowMs: Long): LorepinStats =
        LorepinStats(probes + 1, emitted, ambiguous, misses, nowMs)

    /** 记录一次命中：命中 [hitCount] 条计入 emitted。 */
    fun bumpHit(hitCount: Int): LorepinStats =
        LorepinStats(probes, emitted + hitCount, ambiguous, misses, lastMs)

    /** 记录一次歧义：命中多条条目。 */
    fun bumpAmbiguous(): LorepinStats =
        LorepinStats(probes, emitted, ambiguous + 1, misses, lastMs)

    /** 记录一次未归属或非法入参。 */
    fun bumpMiss(): LorepinStats = LorepinStats(probes, emitted, ambiguous, misses + 1, lastMs)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: LorepinStats): LorepinStats = LorepinStats(
        probes = probes + other.probes,
        emitted = emitted + other.emitted,
        ambiguous = ambiguous + other.ambiguous,
        misses = misses + other.misses,
        lastMs = max(lastMs, other.lastMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): PinSnapshot = PinSnapshot(probes, emitted, ambiguous, misses, lastMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LorepinStats = LorepinStats()
    }
}
