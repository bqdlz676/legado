package io.legado.app.core.host.tableread

/**
 * 读表统计只读快照（供壳层接线观测打点，不参与列宽判定）。
 *
 * @property probes 发起的切表次数（含非法入参与空文本）。
 * @property parsedRows 累计切出的行数。
 * @property misses 无内容或入参非法的次数。
 * @property lastProbeMs 最近一次切表的调用时刻（外部入参，宿主不取系统钟）。
 */
data class TablereadSnapshot(
    val probes: Int,
    val parsedRows: Int,
    val misses: Int,
    val lastProbeMs: Long,
)

/**
 * 切表累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[parsedRows] = 切出行数逐次累加；[misses] = 空结果或非法入参。
 */
class TablereadStats(
    val probes: Int = 0,
    val parsedRows: Int = 0,
    val misses: Int = 0,
    val lastProbeMs: Long = 0L,
) {

    /** 记录一次切表调用，刷新调用时刻。 */
    fun bumpProbe(nowMs: Long): TablereadStats =
        TablereadStats(probes + 1, parsedRows, misses, nowMs)

    /** 记录一次命中：切出 [count] 行计入 parsedRows。 */
    fun bumpHit(count: Int): TablereadStats =
        TablereadStats(probes, parsedRows + count, misses, lastProbeMs)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): TablereadStats =
        TablereadStats(probes, parsedRows, misses + 1, lastProbeMs)

    /** 合并两个计数器：逐字段相加，时刻取较晚者；[Empty] 为单位元。 */
    fun merge(other: TablereadStats): TablereadStats = TablereadStats(
        probes = probes + other.probes,
        parsedRows = parsedRows + other.parsedRows,
        misses = misses + other.misses,
        lastProbeMs = maxOf(lastProbeMs, other.lastProbeMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): TablereadSnapshot =
        TablereadSnapshot(probes, parsedRows, misses, lastProbeMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TablereadStats = TablereadStats()
    }
}
