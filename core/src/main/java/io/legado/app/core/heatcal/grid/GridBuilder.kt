package io.legado.app.core.heatcal.grid

import io.legado.app.core.heatcal.day.DayOfWeek
import io.legado.app.core.heatcal.level.LevelClassifier
import io.legado.app.core.heatcal.level.LevelThreshold

/**
 * 热力网格构建：把日序列表与次数表合成为网格单元列表。
 */
object GridBuilder {

    /**
     * days 中每一天都生成一个单元；counts 缺数据按 0 计。
     * weekRow = DayOfWeek(day) - 1，取值 0..6，与星期行一一对应。
     */
    fun build(days: List<Long>, counts: Map<Long, Int>, t: LevelThreshold): List<HeatCell> {
        val out = ArrayList<HeatCell>(days.size)
        for (day in days) {
            // 缺数据按 0 计：没有阅读记录的日子不抛异常、不丢单元。
            val count = counts[day] ?: 0
            val level = LevelClassifier.of(count, t)
            // 星期值 1..7 折成行号 0..6，便于网格按行排布。
            val weekRow = DayOfWeek.of(day) - 1
            out.add(HeatCell(dayIndex = day, weekRow = weekRow, count = count, level = level))
        }
        return out
    }
}
