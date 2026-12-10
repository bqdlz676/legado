package io.legado.app.core.stats.heat.grid

import io.legado.app.core.stats.heat.day.DayKey
import io.legado.app.core.stats.heat.day.DayOfWeek
import io.legado.app.core.stats.heat.day.DayRange

/**
 * 一笔日读数（不可变纯数据，网格层输入件）。
 *
 * @property day 当日日期
 * @property seconds 当日阅读秒数；负值在汇总侧按 0 入格
 */
data class DayAmount(
    val day: DayKey,
    val seconds: Long,
)

/**
 * 按周对齐的日历网格成品：格子列表 + 几何尺寸 + 月份分界标记。
 *
 * @property cells 区间内每一天一格（缺日补零强度），按日期升序
 * @property shape 网格尺寸（列数 / 行数 / 首周空位）
 * @property monthBoundaries 区间内逢每月首日的日期，升序；供视觉层画月份分界
 */
data class HeatGridResult(
    val cells: List<HeatCell>,
    val shape: GridShape,
    val monthBoundaries: List<DayKey>,
) {

    /**
     * 网格摊薄纯函数件：把一批日读数归到区间内按周对齐的格子。
     *
     * 口径：同日重复读数取最大（打平保留首现，保证确定性）；区间外读数不进格；缺日补强度 0、
     * 标记 [HeatCell.backfilled]；月份分界只标每月首日，区间起点若不是首日由渲染层自行锚定。
     * 纯度：不读系统钟、不持可变状态；同一份输入两次调用结果完全一致。
     */
    companion object {

    /**
     * 构建网格。
     *
     * @param range 闭合日期区间（含两端）
     * @param readings 日读数列表；同日重复取最大，负值按 0
     * @param level 分档裁决件；不传取 [HeatLevel.DEFAULT]
     */
    fun build(
        range: DayRange,
        readings: List<DayAmount>,
        level: HeatLevel = HeatLevel.DEFAULT,
    ): HeatGridResult {
        val byDay = LinkedHashMap<DayKey, Long>()
        for (entry in readings) {
            val clamped = if (entry.seconds < 0L) 0L else entry.seconds
            val previous = byDay[entry.day]
            if (previous == null || clamped > previous) {
                byDay[entry.day] = clamped
            }
        }

        val shape = GridShape.shape(range)
        val cells = ArrayList<HeatCell>(range.size())
        val boundaries = ArrayList<DayKey>()
        val days = range.days()
        for ((index, day) in days.withIndex()) {
            val recorded = byDay.containsKey(day)
            val seconds = byDay[day] ?: 0L
            val tier = level.levelFor(seconds)
            val row = DayOfWeek.dayOfWeek(day)
            val col = (shape.lead + index) / GridShape.ROWS_PER_WEEK
            cells.add(HeatCell(day, row, col, tier, seconds, !recorded))
            if (day.day == 1) boundaries.add(day)
        }
        return HeatGridResult(cells, shape, boundaries)
    }
    }
}
