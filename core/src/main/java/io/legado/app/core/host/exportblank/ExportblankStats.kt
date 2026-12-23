package io.legado.app.core.host.exportblank

/**
 * 空态判定统计只读快照（不可变，外部只读；快照与累计计数分离，避免壳层观测读到中途态）。
 *
 * @property eventTotal Host 收到的事件条数。
 * @property noMarks 判为无划线的次数。
 * @property rangeEmpty 判为范围为空的次数。
 * @property allDuplicates 判为全部重复的次数。
 * @property readyCount 判为可导出的次数。
 */
data class BlankStatsSnapshot(
    val eventTotal: Int,
    val noMarks: Int,
    val rangeEmpty: Int,
    val allDuplicates: Int,
    val readyCount: Int,
)

/**
 * 空态判定统计计数（计数型 monoid；累计计数与状态判定分离，
 * 壳层接线观测只消费 [snapshot]，不参与判定）。
 *
 * 合并规则（[merge]）：逐字段整数相加，零元为 [Empty]，满足结合律且与顺序无关。
 */
data class ExportblankStats(
    val eventTotal: Int = 0,
    val noMarks: Int = 0,
    val rangeEmpty: Int = 0,
    val allDuplicates: Int = 0,
    val readyCount: Int = 0,
) {

    /** 事件计数步进；[n] 为本轮事件条数。 */
    fun bumpEvent(n: Int = 1): ExportblankStats = copy(eventTotal = eventTotal + n)

    /** 无划线计数步进；[n] 为本轮命中次数。 */
    fun bumpNoMarks(n: Int = 1): ExportblankStats = copy(noMarks = noMarks + n)

    /** 范围空计数步进；[n] 为本轮命中次数。 */
    fun bumpRangeEmpty(n: Int = 1): ExportblankStats = copy(rangeEmpty = rangeEmpty + n)

    /** 全重复计数步进；[n] 为本轮命中次数。 */
    fun bumpAllDuplicates(n: Int = 1): ExportblankStats = copy(allDuplicates = allDuplicates + n)

    /** 可导出计数步进；[n] 为本轮命中次数。 */
    fun bumpReady(n: Int = 1): ExportblankStats = copy(readyCount = readyCount + n)

    /** 合并另一组统计：逐字段相加；[Empty] 为零元。 */
    fun merge(other: ExportblankStats): ExportblankStats = ExportblankStats(
        eventTotal = eventTotal + other.eventTotal,
        noMarks = noMarks + other.noMarks,
        rangeEmpty = rangeEmpty + other.rangeEmpty,
        allDuplicates = allDuplicates + other.allDuplicates,
        readyCount = readyCount + other.readyCount,
    )

    /** 只读快照：字段固定，供后续接线观测打点。 */
    fun snapshot(): BlankStatsSnapshot = BlankStatsSnapshot(
        eventTotal = eventTotal,
        noMarks = noMarks,
        rangeEmpty = rangeEmpty,
        allDuplicates = allDuplicates,
        readyCount = readyCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExportblankStats = ExportblankStats()
    }
}
