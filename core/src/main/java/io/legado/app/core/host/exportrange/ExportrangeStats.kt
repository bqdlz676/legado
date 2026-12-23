package io.legado.app.core.host.exportrange

/**
 * 范围计算统计只读快照（不可变，外部只读；快照与累计计数分离，避免壳层观测读到中途态）。
 *
 * @property eventTotal Host 收到的事件条数。
 * @property matched 历次命中的条目条数。
 * @property swapped 区间起止被交换修正的次数。
 * @property emptyHit 无命中的解析次数。
 * @property selectedMatched 勾选模式下命中的条目条数。
 */
data class RangeStatsSnapshot(
    val eventTotal: Int,
    val matched: Int,
    val swapped: Int,
    val emptyHit: Int,
    val selectedMatched: Int,
)

/**
 * 范围计算统计计数（计数型 monoid；累计计数与状态判定分离，
 * 壳层接线观测只消费 [snapshot]，不参与判定）。
 *
 * 合并规则（[merge]）：逐字段整数相加，零元为 [Empty]，满足结合律且与顺序无关。
 */
data class ExportrangeStats(
    val eventTotal: Int = 0,
    val matched: Int = 0,
    val swapped: Int = 0,
    val emptyHit: Int = 0,
    val selectedMatched: Int = 0,
) {

    /** 事件计数步进；[n] 为本轮事件条数。 */
    fun bumpEvent(n: Int = 1): ExportrangeStats = copy(eventTotal = eventTotal + n)

    /** 命中计数步进；[n] 为本轮命中条数。 */
    fun bumpMatched(n: Int = 1): ExportrangeStats = copy(matched = matched + n)

    /** 交换计数步进；[n] 为本轮被交换的区间数。 */
    fun bumpSwapped(n: Int = 1): ExportrangeStats = copy(swapped = swapped + n)

    /** 空命中计数步进；[n] 为本轮无命中次数。 */
    fun bumpEmptyHit(n: Int = 1): ExportrangeStats = copy(emptyHit = emptyHit + n)

    /** 勾选命中计数步进；[n] 为本轮勾选项命中条数。 */
    fun bumpSelectedMatched(n: Int = 1): ExportrangeStats =
        copy(selectedMatched = selectedMatched + n)

    /** 合并另一组统计：逐字段相加；[Empty] 为零元。 */
    fun merge(other: ExportrangeStats): ExportrangeStats = ExportrangeStats(
        eventTotal = eventTotal + other.eventTotal,
        matched = matched + other.matched,
        swapped = swapped + other.swapped,
        emptyHit = emptyHit + other.emptyHit,
        selectedMatched = selectedMatched + other.selectedMatched,
    )

    /** 只读快照：字段固定，供后续接线观测打点。 */
    fun snapshot(): RangeStatsSnapshot = RangeStatsSnapshot(
        eventTotal = eventTotal,
        matched = matched,
        swapped = swapped,
        emptyHit = emptyHit,
        selectedMatched = selectedMatched,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExportrangeStats = ExportrangeStats()
    }
}
