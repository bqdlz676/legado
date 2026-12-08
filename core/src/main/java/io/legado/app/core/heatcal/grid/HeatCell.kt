package io.legado.app.core.heatcal.grid

import io.legado.app.core.heatcal.level.HeatLevel

/**
 * 网格单元：某一天在热力图中的落位、阅读次数与分级。
 * weekRow 为所在星期行（0=周一 … 6=周日），与 GridBuilder 的行排布一致。
 */
data class HeatCell(
    val dayIndex: Long,
    val weekRow: Int,
    val count: Int,
    val level: HeatLevel
)
