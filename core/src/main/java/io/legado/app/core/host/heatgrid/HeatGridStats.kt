package io.legado.app.core.host.heatgrid

/**
 * 一组网格格点的汇总统计（纯整数；空集归零，不用 null）。
 */
data class HeatGridStats(
    val total: Int,
    val readyCount: Int,
    val degradedCount: Int,
    val emptyCount: Int,
    val failedCount: Int,
    val inMonthCount: Int,
    val outsideMonthCount: Int,
    val rowCount: Int,
    /** 有效行下限；无任何行列可算的单元格时为 0 空态占位，不是真实行号。 */
    val minRow: Int,
    /** 有效行上限；无任何行列可算的单元格时为 0 空态占位，不是真实行号。 */
    val maxRow: Int,
    val weekendCount: Int,
) {

    companion object {

        /** 周末列计数：列号命中 weekendColumns 即计入；周末列由调用方按周起始口径传入。 */
        fun weekendCountOf(cells: List<HeatGridModel>, weekendColumns: List<Int>): Int {
            val set = weekendColumns.toSet()
            var count = 0
            for (cell in cells) {
                if (set.contains(cell.column)) count++
            }
            return count
        }

        /** 对 [HeatGridModel] 列表做状态、月份归属与行跨度汇总。 */
        fun summarize(cells: List<HeatGridModel>, weekendColumns: List<Int>): HeatGridStats {
            var ready = 0
            var degraded = 0
            var empty = 0
            var failed = 0
            var inMonth = 0
            var outside = 0
            var minRow = 0
            var maxRow = 0
            var hasRow = false
            for (cell in cells) {
                when (cell.state) {
                    HeatGridState.Ready -> ready++
                    HeatGridState.Degraded -> degraded++
                    HeatGridState.Empty -> empty++
                    HeatGridState.Failed -> failed++
                }
                if (cell.inCurrentMonth) inMonth++ else outside++
                // 行跨度只统计行列可算的 Ready/Degraded；Empty/Failed 的 row=-1 是未决空态，不计入跨度。
                if (cell.state == HeatGridState.Ready || cell.state == HeatGridState.Degraded) {
                    if (!hasRow) {
                        minRow = cell.row
                        maxRow = cell.row
                        hasRow = true
                    } else {
                        if (cell.row < minRow) minRow = cell.row
                        if (cell.row > maxRow) maxRow = cell.row
                    }
                }
            }
            // 无任何有效行时 rowCount=0；minRow/maxRow 保持 0 空态占位，不是真实行号。
            val rowCount = if (hasRow) maxRow - minRow + 1 else 0
            return HeatGridStats(
                total = cells.size,
                readyCount = ready,
                degradedCount = degraded,
                emptyCount = empty,
                failedCount = failed,
                inMonthCount = inMonth,
                outsideMonthCount = outside,
                rowCount = rowCount,
                minRow = minRow,
                maxRow = maxRow,
                weekendCount = weekendCountOf(cells, weekendColumns),
            )
        }
    }
}
