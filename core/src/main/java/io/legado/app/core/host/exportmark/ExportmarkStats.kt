package io.legado.app.core.host.exportmark

/**
 * 划线装配统计只读快照（不可变，外部只读；为什么：快照与累计计数分离，
 * 换副本不改原值，避免壳层观测读到中途态）。
 *
 * @property eventTotal Host 收到的事件条数。
 * @property loaded 历次装载的原始条目条数。
 * @property kept 去重修复后保留的条目条数。
 * @property deduped 被同键重复剔除的条数。
 * @property repaired 越界区间被钳制 / 交换的条数。
 * @property emitted 已装配为导出行的条数。
 */
data class MarkStatsSnapshot(
    val eventTotal: Int,
    val loaded: Int,
    val kept: Int,
    val deduped: Int,
    val repaired: Int,
    val emitted: Int,
)

/**
 * 划线装配统计计数（计数型 monoid；累计计数与状态判定分离，
 * 壳层接线观测只消费 [snapshot]，不参与判定）。
 *
 * 合并规则（[merge]）：逐字段整数相加，零元为 [Empty]，满足结合律且与顺序无关。
 */
data class ExportmarkStats(
    val eventTotal: Int = 0,
    val loaded: Int = 0,
    val kept: Int = 0,
    val deduped: Int = 0,
    val repaired: Int = 0,
    val emitted: Int = 0,
) {

    /** 事件计数步进；[n] 为本轮事件条数。 */
    fun bumpEvent(n: Int = 1): ExportmarkStats = copy(eventTotal = eventTotal + n)

    /** 装载计数步进；[n] 为本轮原始条目条数。 */
    fun bumpLoaded(n: Int = 1): ExportmarkStats = copy(loaded = loaded + n)

    /** 保留计数步进；[n] 为本轮去重后保留条数。 */
    fun bumpKept(n: Int = 1): ExportmarkStats = copy(kept = kept + n)

    /** 去重计数步进；[n] 为本轮被剔除的重复条数。 */
    fun bumpDeduped(n: Int = 1): ExportmarkStats = copy(deduped = deduped + n)

    /** 修复计数步进；[n] 为本轮被钳制 / 交换的条数。 */
    fun bumpRepaired(n: Int = 1): ExportmarkStats = copy(repaired = repaired + n)

    /** 导出计数步进；[n] 为本轮落成导出行的条数。 */
    fun bumpEmitted(n: Int = 1): ExportmarkStats = copy(emitted = emitted + n)

    /** 合并另一组统计：逐字段相加；[Empty] 为零元。 */
    fun merge(other: ExportmarkStats): ExportmarkStats = ExportmarkStats(
        eventTotal = eventTotal + other.eventTotal,
        loaded = loaded + other.loaded,
        kept = kept + other.kept,
        deduped = deduped + other.deduped,
        repaired = repaired + other.repaired,
        emitted = emitted + other.emitted,
    )

    /** 只读快照：字段固定，供后续接线观测打点。 */
    fun snapshot(): MarkStatsSnapshot = MarkStatsSnapshot(
        eventTotal = eventTotal,
        loaded = loaded,
        kept = kept,
        deduped = deduped,
        repaired = repaired,
        emitted = emitted,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExportmarkStats = ExportmarkStats()
    }
}
