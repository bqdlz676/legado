package io.legado.app.core.heatcal

import io.legado.app.core.heatcal.grid.GridBuilder
import io.legado.app.core.heatcal.grid.HeatCell
import io.legado.app.core.heatcal.grid.StatsBuilder
import io.legado.app.core.heatcal.level.HeatLevel
import io.legado.app.core.heatcal.level.LevelThreshold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 网格构建与统计验收：weekRow 落位、缺数据归零、活跃天数、最长连续、均值除零、空表全 0。
 */
class GridBuilderTest {

    private val t = LevelThreshold(low = 1, mid = 3, high = 6, max = 10)

    @Test
    fun `build assigns weekRow zero to six`() {
        // day 0 周四 → weekRow 3；连续 7 天覆盖 0..6。
        val days = listOf(0L, 1L, 2L, 3L, 4L, 5L, 6L)
        val cells = GridBuilder.build(days, emptyMap(), t)
        assertEquals(7, cells.size)
        assertEquals(3, cells[0].weekRow)
        assertTrue(cells.all { it.weekRow in 0..6 })
    }

    @Test
    fun `missing count treated as zero`() {
        val cells = GridBuilder.build(listOf(0L, 1L), mapOf(0L to 5), t)
        assertEquals(5, cells[0].count)
        assertEquals(0, cells[1].count)
    }

    @Test
    fun `stats count active days and total days`() {
        val cells = listOf(
            HeatCell(0L, 3, 3, HeatLevel.MID),
            HeatCell(1L, 4, 0, HeatLevel.NONE),
            HeatCell(2L, 5, 7, HeatLevel.HIGH)
        )
        val stats = StatsBuilder.build(cells)
        assertEquals(3, stats.totalDays)
        assertEquals(2, stats.activeDays)
    }

    @Test
    fun `stats longest streak adjacent dayIndex`() {
        // 0-1 相邻成一段；2 缺失；3-4 相邻成一段；最长连续为 2。
        val cells = listOf(
            HeatCell(0L, 3, 2, HeatLevel.LOW),
            HeatCell(1L, 4, 2, HeatLevel.LOW),
            HeatCell(3L, 6, 2, HeatLevel.LOW),
            HeatCell(4L, 0, 2, HeatLevel.LOW)
        )
        val stats = StatsBuilder.build(cells)
        assertEquals(2, stats.maxStreak)
    }

    @Test
    fun `avg per active day avoids divide by zero`() {
        val cells = listOf(HeatCell(0L, 3, 0, HeatLevel.NONE))
        val stats = StatsBuilder.build(cells)
        assertEquals(0, stats.activeDays)
        assertEquals(0f, stats.avgPerActiveDay, 0.0001f)
    }

    @Test
    fun `empty table all zeros`() {
        val stats = StatsBuilder.build(emptyList())
        assertEquals(0, stats.totalDays)
        assertEquals(0, stats.activeDays)
        assertEquals(0, stats.maxStreak)
        assertEquals(0f, stats.avgPerActiveDay, 0.0001f)
    }

    @Test
    fun `avg computed over active days only`() {
        // 活跃日两天，次数 4+6=10，均值 5；非活跃日不进分母。
        val cells = listOf(
            HeatCell(0L, 3, 4, HeatLevel.MID),
            HeatCell(1L, 4, 0, HeatLevel.NONE),
            HeatCell(2L, 5, 6, HeatLevel.HIGH)
        )
        val stats = StatsBuilder.build(cells)
        assertEquals(5f, stats.avgPerActiveDay, 0.0001f)
    }
}
