package io.legado.app.core.host.heatcell

/**
 * 单日热力格四态。
 * Ready：字数与目标均有效且已达标；Degraded：有效但未达标；Empty：当日无阅读记录或目标未设；
 * Failed：入参非法。为什么用 sealed：禁止 null 兜底，上层 when 必须穷举四态。
 */
sealed interface HeatCellState {
    object Ready : HeatCellState
    object Degraded : HeatCellState
    object Empty : HeatCellState
    object Failed : HeatCellState
}

/**
 * 某日阅读热力格。
 * dayIndex：自纪元起的日序号（纯整数，不取系统时钟）；words：当日阅读字数；target：当日目标字数。
 * level：0..4 五档，阈值 0/500/2000/6000/12000；ratio：完成百分比，整数截断；isBlank：空白日。
 */
data class HeatCellModel(
    val dayIndex: Int,
    val words: Int,
    val target: Int,
    val level: Int,
    val isBlank: Boolean,
    val ratio: Int,
    val state: HeatCellState,
)
