package io.legado.app.core.host.dicscan

/**
 * 扫描统计只读快照（供壳层接线观测打点，不参与取词判定）。
 *
 * @property scans 发起的扫描次数（含非法入参）。
 * @property emitted 累计发出的候选条数。
 * @property misses 未取到候选或入参非法的次数。
 */
data class DicscanSnapshot(
    val scans: Int,
    val emitted: Int,
    val misses: Int,
)

/**
 * 扫描累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[scans] = 每一次有效调用；[emitted] = 候选条数逐次累加；[misses] = 空结果或非法入参。
 */
class DicscanStats(
    val scans: Int = 0,
    val emitted: Int = 0,
    val misses: Int = 0,
) {

    /** 记录一次扫描调用。 */
    fun bumpScan(): DicscanStats = DicscanStats(scans + 1, emitted, misses)

    /** 记录一次命中：候选 [count] 条计入 emitted。 */
    fun bumpHit(count: Int): DicscanStats = DicscanStats(scans, emitted + count, misses)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): DicscanStats = DicscanStats(scans, emitted, misses + 1)

    /** 合并两个计数器：逐字段相加；[Empty] 为单位元。 */
    fun merge(other: DicscanStats): DicscanStats = DicscanStats(
        scans = scans + other.scans,
        emitted = emitted + other.emitted,
        misses = misses + other.misses,
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): DicscanSnapshot = DicscanSnapshot(scans, emitted, misses)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DicscanStats = DicscanStats()
    }
}
