package io.legado.app.core.stats.heat.grid

import io.legado.app.core.stats.heat.day.DayOfWeek
import io.legado.app.core.stats.heat.day.DayRange

/**
 * 网格几何尺寸纯计算件：由起止日推出列数、行数与首周空位偏移。
 *
 * 口径：行固定 7（周日为行首）；首列从起点所在周的周日起排，[lead] 为起点之前需要补的
 * 空位行数；列数 = 空位 + 区间天数后按 7 向上取整。跨年区间同样按自然周对齐，不越出区间：
 * 区间外的空位只占坐标，不产出阅读格子。
 *
 * @property cols 列数（一周一列，0 起编号的上界为 cols-1）
 * @property rows 行数，恒为 7
 * @property lead 起点日在首列之前的空位偏移（0..6）
 */
data class GridShape(
    val cols: Int,
    val rows: Int,
    val lead: Int,
) {

    init {
        require(cols >= 1) { "列数至少 1，实际 $cols" }
        require(rows == 7) { "行数恒为 7，实际 $rows" }
        require(lead in 0..6) { "空位偏移越界：$lead" }
    }

    companion object {

        /** 一周行数。 */
        const val ROWS_PER_WEEK: Int = 7

        /** 由区间推几何：起点星期定首周空位，总格数除 7 向上取整得列数。 */
        fun shape(range: DayRange): GridShape {
            val lead = DayOfWeek.dayOfWeek(range.start)
            val totalCells = lead + range.size()
            val cols = (totalCells + ROWS_PER_WEEK - 1) / ROWS_PER_WEEK
            return GridShape(cols = cols, rows = ROWS_PER_WEEK, lead = lead)
        }
    }
}
