package io.legado.app.core.host.heatgrid

/**
 * 网格定位四态。
 * Ready：落在当前月份区间；Degraded：位置可算但属相邻月份（置灰格）；Empty：月份区间为空；
 * Failed：入参非法。为什么用 sealed：禁止 null 兜底，上层 when 必须穷举四态。
 */
sealed interface HeatGridState {
    object Ready : HeatGridState
    object Degraded : HeatGridState
    object Empty : HeatGridState
    object Failed : HeatGridState
}

/**
 * 某日在 7×N 热力网格中的坐标。
 * dayIndex：日序号；weekStartOffset：周起始偏移（0..6，列 0 对应的星期）；
 * column：列 0..6；row / weekIndex：行（周序号）；inCurrentMonth：是否落在给定月份区间。
 */
data class HeatGridModel(
    val dayIndex: Int,
    val weekStartOffset: Int,
    val column: Int,
    val row: Int,
    val weekIndex: Int,
    val inCurrentMonth: Boolean,
    val state: HeatGridState,
)
