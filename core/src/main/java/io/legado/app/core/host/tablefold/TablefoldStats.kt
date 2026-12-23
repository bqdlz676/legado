package io.legado.app.core.host.tablefold

/**
 * 展开统计只读快照（供壳层接线观测打点，不参与继承判定）。
 *
 * @property probes 发起的展开次数（含非法入参与空表帧）。
 * @property foldedCells 累计展开的格数。
 * @property misses 无内容或入参非法的次数。
 * @property lastProbeMs 最近一次展开的调用时刻（外部入参，宿主不取系统钟）。
 */
data class TablefoldSnapshot(
    val probes: Int,
    val foldedCells: Int,
    val misses: Int,
    val lastProbeMs: Long,
)

/**
 * 展开累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[foldedCells] = 展开格数逐次累加；[misses] = 空结果或非法入参。
 */
class TablefoldStats(
    val probes: Int = 0,
    val foldedCells: Int = 0,
    val misses: Int = 0,
    val lastProbeMs: Long = 0L,
) {

    /** 记录一次展开调用，刷新调用时刻。 */
    fun bumpProbe(nowMs: Long): TablefoldStats =
        TablefoldStats(probes + 1, foldedCells, misses, nowMs)

    /** 记录一次命中：展开 [count] 格计入 foldedCells。 */
    fun bumpHit(count: Int): TablefoldStats =
        TablefoldStats(probes, foldedCells + count, misses, lastProbeMs)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): TablefoldStats =
        TablefoldStats(probes, foldedCells, misses + 1, lastProbeMs)

    /** 合并两个计数器：逐字段相加，时刻取较晚者；[Empty] 为单位元。 */
    fun merge(other: TablefoldStats): TablefoldStats = TablefoldStats(
        probes = probes + other.probes,
        foldedCells = foldedCells + other.foldedCells,
        misses = misses + other.misses,
        lastProbeMs = maxOf(lastProbeMs, other.lastProbeMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): TablefoldSnapshot =
        TablefoldSnapshot(probes, foldedCells, misses, lastProbeMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TablefoldStats = TablefoldStats()
    }
}
