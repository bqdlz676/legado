package io.legado.app.core.host.tablerank

/**
 * 判别统计只读快照（供壳层接线观测打点，不参与列分判定）。
 *
 * @property probes 发起的判别次数（含非法入参与空表帧）。
 * @property scoredColumns 累计打分的列数。
 * @property misses 无数据或入参非法的次数。
 * @property lastProbeMs 最近一次判别的调用时刻（外部入参，宿主不取系统钟）。
 */
data class TablerankSnapshot(
    val probes: Int,
    val scoredColumns: Int,
    val misses: Int,
    val lastProbeMs: Long,
)

/**
 * 判别累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[scoredColumns] = 打分列数逐次累加；[misses] = 空结果或非法入参。
 */
class TablerankStats(
    val probes: Int = 0,
    val scoredColumns: Int = 0,
    val misses: Int = 0,
    val lastProbeMs: Long = 0L,
) {

    /** 记录一次判别调用，刷新调用时刻。 */
    fun bumpProbe(nowMs: Long): TablerankStats =
        TablerankStats(probes + 1, scoredColumns, misses, nowMs)

    /** 记录一次命中：打分 [count] 列计入 scoredColumns。 */
    fun bumpHit(count: Int): TablerankStats =
        TablerankStats(probes, scoredColumns + count, misses, lastProbeMs)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): TablerankStats =
        TablerankStats(probes, scoredColumns, misses + 1, lastProbeMs)

    /** 合并两个计数器：逐字段相加，时刻取较晚者；[Empty] 为单位元。 */
    fun merge(other: TablerankStats): TablerankStats = TablerankStats(
        probes = probes + other.probes,
        scoredColumns = scoredColumns + other.scoredColumns,
        misses = misses + other.misses,
        lastProbeMs = maxOf(lastProbeMs, other.lastProbeMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): TablerankSnapshot =
        TablerankSnapshot(probes, scoredColumns, misses, lastProbeMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TablerankStats = TablerankStats()
    }
}
