package io.legado.app.core.host.heatgrid

/** 网格列数固定为 7（周一到周日或周日到周六，由周起始偏移决定）。 */
const val HEAT_GRID_COLUMNS = 7

/**
 * 日序号到 7×N 网格坐标的换算入口（纯 JVM 整数运算）。
 * 时间由 dayIndex 与 nowMs 入参给出，不取系统时钟；月份归属由 monthStartIndex + monthLength 界定。
 */
class HeatGridHost {

    /** 周起始偏移归一到 0..6，负偏移按周回绕。 */
    fun normalizeOffset(offset: Int): Int = ((offset % HEAT_GRID_COLUMNS) + HEAT_GRID_COLUMNS) % HEAT_GRID_COLUMNS

    /** 列号：偏移后落在周内第几天，0..6。 */
    fun columnOf(dayIndex: Int, offset: Int): Int {
        val off = normalizeOffset(offset)
        return (((dayIndex + off) % HEAT_GRID_COLUMNS) + HEAT_GRID_COLUMNS) % HEAT_GRID_COLUMNS
    }

    /** 行号（周序号）：偏移后按周向下取整；dayIndex 与偏移均非负时即整除。 */
    fun rowOf(dayIndex: Int, offset: Int): Int {
        val off = normalizeOffset(offset)
        return Math.floorDiv(dayIndex + off, HEAT_GRID_COLUMNS)
    }

    /** 是否落在月份区间 [monthStartIndex, monthStartIndex + monthLength)；长度非正一律不算。 */
    fun isInMonth(dayIndex: Int, monthStartIndex: Int, monthLength: Int): Boolean {
        if (monthLength <= 0) return false
        return dayIndex >= monthStartIndex && dayIndex < monthStartIndex + monthLength
    }

    /**
     * 解析某日网格坐标。
     * 非法（dayIndex/monthStartIndex/monthLength 为负，nowMs 为负）→ Failed；
     * monthLength == 0 → Empty；在月份内 → Ready；在月份外 → Degraded。
     * 偏移先归一到 0..6 再算行列，保证负偏移回绕一致；月份归属只看区间左闭右开，不依赖系统星期。
     */
    fun resolve(
        dayIndex: Int,
        weekStartOffset: Int,
        monthStartIndex: Int,
        monthLength: Int,
        nowMs: Long,
    ): HeatGridModel {
        if (dayIndex < 0 || monthStartIndex < 0 || monthLength < 0 || nowMs < 0) {
            return HeatGridModel(dayIndex, weekStartOffset, -1, -1, -1, false, HeatGridState.Failed)
        }
        if (monthLength == 0) {
            return HeatGridModel(dayIndex, normalizeOffset(weekStartOffset), -1, -1, -1, false, HeatGridState.Empty)
        }
        val off = normalizeOffset(weekStartOffset)
        val column = columnOf(dayIndex, off)
        val row = rowOf(dayIndex, off)
        val inMonth = isInMonth(dayIndex, monthStartIndex, monthLength)
        val state = if (inMonth) HeatGridState.Ready else HeatGridState.Degraded
        return HeatGridModel(dayIndex, off, column, row, row, inMonth, state)
    }
}
