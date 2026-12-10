package io.legado.app.core.stats.heat.grid

import io.legado.app.core.stats.heat.day.DayKey
import io.legado.app.core.stats.heat.day.DayRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * grid 子包单测：分档阈值等号边界、负数归零、网格补零、月份分界、同日取最大、跨年不越界、
 * 几何列数与行坐标。纯 JVM；只写不跑，编译留待云端 CI。
 */
class GridTest {

    private fun day(y: Int, m: Int, d: Int) = DayKey(y, m, d)

    private fun cellOn(grid: HeatGridResult, key: DayKey): HeatCell =
        grid.cells.first { it.day == key }

    // —— 分档阈值边界（默认 300 / 900 / 1800 / 3600 秒）——

    @Test
    fun `零与负数落 0 档`() {
        assertEquals(0, HeatLevel.DEFAULT.levelFor(0))
        assertEquals(0, HeatLevel.DEFAULT.levelFor(-5))
    }

    @Test
    fun `阈值等号归上一档`() {
        assertEquals(1, HeatLevel.DEFAULT.levelFor(300))
        assertEquals(2, HeatLevel.DEFAULT.levelFor(900))
        assertEquals(3, HeatLevel.DEFAULT.levelFor(1800))
        assertEquals(4, HeatLevel.DEFAULT.levelFor(3600))
    }

    @Test
    fun `档间区间与超末档封顶`() {
        assertEquals(2, HeatLevel.DEFAULT.levelFor(301))
        assertEquals(3, HeatLevel.DEFAULT.levelFor(901))
        assertEquals(4, HeatLevel.DEFAULT.levelFor(1801))
        assertEquals(4, HeatLevel.DEFAULT.levelFor(7200))
    }

    // —— 网格补零与记录格 ——

    @Test
    fun `缺日补零强度且标记 backfilled`() {
        val range = requireNotNull(DayRange.of(day(2026, 12, 1), day(2026, 12, 7))) { "合法区间应开出" }
        val readings = listOf(DayAmount(day(2026, 12, 3), 400L))
        val grid = HeatGridResult.build(range, readings)

        assertEquals(7, grid.cells.size)
        assertEquals(6, grid.cells.count { it.backfilled })
        val recorded = cellOn(grid, day(2026, 12, 3))
        assertEquals(false, recorded.backfilled)
        assertEquals(400L, recorded.seconds)
        assertEquals(2, recorded.level)
        val missing = cellOn(grid, day(2026, 12, 2))
        assertEquals(true, missing.backfilled)
        assertEquals(0L, missing.seconds)
        assertEquals(0, missing.level)
    }

    @Test
    fun `几何首周空位与列数`() {
        val range = requireNotNull(DayRange.of(day(2026, 12, 1), day(2026, 12, 7))) { "合法区间应开出" }
        val grid = HeatGridResult.build(range, emptyList<DayAmount>())
        assertEquals(2, grid.shape.lead)   // 12-01 周二
        assertEquals(2, grid.shape.cols)
        assertEquals(7, grid.shape.rows)
        assertEquals(4, cellOn(grid, day(2026, 12, 3)).row)  // 12-03 周四
    }

    // —— 月份分界标记 ——

    @Test
    fun `跨月区间标出每月首日`() {
        val range = requireNotNull(DayRange.of(day(2026, 11, 30), day(2026, 12, 7))) { "合法区间应开出" }
        val grid = HeatGridResult.build(range, emptyList<DayAmount>())
        assertEquals(listOf(day(2026, 12, 1)), grid.monthBoundaries)
    }

    // —— 同日重复取最大 ——

    @Test
    fun `同日重复读数保留较大者`() {
        val range = requireNotNull(DayRange.of(day(2026, 12, 1), day(2026, 12, 2))) { "合法区间应开出" }
        val readings = listOf(
            DayAmount(day(2026, 12, 1), 120L),
            DayAmount(day(2026, 12, 1), 400L),
            DayAmount(day(2026, 12, 1), 60L),
        )
        val grid = HeatGridResult.build(range, readings)
        assertEquals(400L, cellOn(grid, day(2026, 12, 1)).seconds)
    }

    // —— 跨年不越界 ——

    @Test
    fun `跨年区间格子数等于区间天数且不越界`() {
        val range = requireNotNull(DayRange.of(day(2026, 12, 28), day(2027, 1, 3))) { "合法区间应开出" }
        val grid = HeatGridResult.build(range, listOf(DayAmount(day(2026, 12, 31), 90L)))
        assertEquals(7, grid.cells.size)
        assertTrue(grid.cells.all { range.contains(it.day) })
        assertEquals(2, grid.shape.cols)
        assertEquals(day(2026, 12, 28), grid.cells.first().day)
        assertEquals(day(2027, 1, 3), grid.cells.last().day)
    }

    @Test
    fun `区间外读数不进格`() {
        val range = requireNotNull(DayRange.of(day(2026, 12, 1), day(2026, 12, 7))) { "合法区间应开出" }
        val readings = listOf(DayAmount(day(2026, 11, 30), 500L))
        val grid = HeatGridResult.build(range, readings)
        assertTrue(grid.cells.all { it.backfilled })
    }
}
