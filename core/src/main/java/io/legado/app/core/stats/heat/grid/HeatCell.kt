package io.legado.app.core.stats.heat.grid

import io.legado.app.core.stats.heat.day.DayKey

/**
 * 一个日历格子：日期 + 强度档 + 当日秒数 + 补零标记，并携带行列坐标供平铺渲染。
 *
 * 为什么坐标与数据捆在同一格：渲染层按格平铺即可，不再二次查表；内核只出描述，不持绘制状态。
 *
 * @property day 格子对应日期
 * @property row 行号 0..6（0=周日 … 6=周六，口径同 [io.legado.app.core.stats.heat.day.DayOfWeek]）
 * @property col 列号 0 起，一列对应一个自然周
 * @property level 强度档 0..4；0 恒为零值 / 补零档
 * @property seconds 入格秒数；缺日补 0，负数已在汇总侧钳为 0
 * @property backfilled true = 区间内该日无任何输入，按区间补零；false = 有输入（含秒数为 0）
 */
data class HeatCell(
    val day: DayKey,
    val row: Int,
    val col: Int,
    val level: Int,
    val seconds: Long,
    val backfilled: Boolean,
) {

    init {
        require(level in 0..4) { "强度档越界：$level（应为 0..4）" }
        require(row in 0..6) { "行号越界：$row（应为 0..6）" }
    }
}
