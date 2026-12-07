package io.legado.app.core.host.tablecite

/**
 * 互转统计只读快照（供壳层接线观测打点，不参与换算判定）。
 *
 * @property probes 发起的互转次数（含非法入参与空地址）。
 * @property encoded 累计编码成功次数。
 * @property decoded 累计解码成功次数。
 * @property misses 无内容或入参非法的次数。
 * @property lastProbeMs 最近一次互转的调用时刻（外部入参，宿主不取系统钟）。
 */
data class TableciteSnapshot(
    val probes: Int,
    val encoded: Int,
    val decoded: Int,
    val misses: Int,
    val lastProbeMs: Long,
)

/**
 * 互转累计计数器（不可变；bump / merge 均返回新实例，不就地改）。
 *
 * 口径：[probes] = 每一次有效调用；[encoded] / [decoded] 按方向逐次累加；[misses] = 空结果或非法入参。
 */
class TableciteStats(
    val probes: Int = 0,
    val encoded: Int = 0,
    val decoded: Int = 0,
    val misses: Int = 0,
    val lastProbeMs: Long = 0L,
) {

    /** 记录一次互转调用，刷新调用时刻。 */
    fun bumpProbe(nowMs: Long): TableciteStats =
        TableciteStats(probes + 1, encoded, decoded, misses, nowMs)

    /** 记录一次编码成功。 */
    fun bumpEncoded(): TableciteStats =
        TableciteStats(probes, encoded + 1, decoded, misses, lastProbeMs)

    /** 记录一次解码成功。 */
    fun bumpDecoded(): TableciteStats =
        TableciteStats(probes, encoded, decoded + 1, misses, lastProbeMs)

    /** 记录一次空结果或非法入参。 */
    fun bumpMiss(): TableciteStats =
        TableciteStats(probes, encoded, decoded, misses + 1, lastProbeMs)

    /** 合并两个计数器：逐字段相加，时刻取较晚者；[Empty] 为单位元。 */
    fun merge(other: TableciteStats): TableciteStats = TableciteStats(
        probes = probes + other.probes,
        encoded = encoded + other.encoded,
        decoded = decoded + other.decoded,
        misses = misses + other.misses,
        lastProbeMs = maxOf(lastProbeMs, other.lastProbeMs),
    )

    /** 只读快照：字段名稳定，供观测层消费。 */
    fun snapshot(): TableciteSnapshot =
        TableciteSnapshot(probes, encoded, decoded, misses, lastProbeMs)

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TableciteStats = TableciteStats()
    }
}
