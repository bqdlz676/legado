package io.legado.app.core.host.statsheet.window

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 窗口折叠层单测：切分边界、越窗校验、去重升序、空窗补齐与标签渲染（纯 JVM，只用 org.junit）。
 *
 * 核验日历：2026-11-30 周一、12-06 周日、12-07 周一；周窗取 12/7–12/13，终点 12/14 00:00 排他。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class WindowSplitterTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val splitter = WindowSplitter(zone)
    private val merger = WindowMerger()
    private val labeler = WindowLabel(zone)

    private fun epoch(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun `日窗切到本地零点首尾排他`() {
        // 红点：日窗起点未落到本地 00:00，或终点未排他，本用例红。
        val window = splitter.containing(epoch(2026, 12, 6, 10, 30), StatsWindow.Type.DAY)
        assertEquals(epoch(2026, 12, 6), window.startMs)
        assertEquals(epoch(2026, 12, 7), window.endMs)
        assertTrue(window.contains(window.startMs))
        assertFalse(window.contains(window.endMs))
    }

    @Test
    fun `周窗周一起算覆盖周一到周日`() {
        // 红点：周起点错按周日，或终点未到下周一 00:00，本用例红。
        val window = splitter.containing(epoch(2026, 12, 7, 9, 0), StatsWindow.Type.WEEK)
        assertEquals(epoch(2026, 12, 7), window.startMs)
        assertEquals(epoch(2026, 12, 14), window.endMs)
    }

    @Test
    fun `周日归属上一周窗`() {
        // 红点：周日被并入新周，本用例红；12-06 周日应落在 11/30–12/6 周窗。
        val sunday = splitter.containing(epoch(2026, 12, 6, 23, 59), StatsWindow.Type.WEEK)
        assertEquals(epoch(2026, 11, 30), sunday.startMs)
        assertEquals(epoch(2026, 12, 7), sunday.endMs)
    }

    @Test
    fun `月窗切到月初与下月初排他`() {
        // 红点：月窗起点未到当月 1 日 00:00，或终点未到下月 1 日，本用例红。
        val window = splitter.containing(epoch(2026, 12, 15), StatsWindow.Type.MONTH)
        assertEquals(epoch(2026, 12, 1), window.startMs)
        assertEquals(epoch(2027, 1, 1), window.endMs)
    }

    @Test
    fun `终点不大于起点抛非法参数`() {
        // 红点：退化窗被静默放行，本用例红。
        assertThrows(IllegalArgumentException::class.java) {
            StatsWindow(StatsWindow.Type.DAY, 1000L, 1000L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            StatsWindow(StatsWindow.Type.DAY, 2000L, 1000L)
        }
    }

    @Test
    fun `归并按起点去重并升序`() {
        // 红点：重复起点未去重，或出口未按起点升序，本用例红。
        val first = splitter.containing(epoch(2026, 12, 6), StatsWindow.Type.DAY)
        val third = splitter.containing(epoch(2026, 12, 8), StatsWindow.Type.DAY)
        val merged = merger.dedupSort(listOf(third, first, first))
        assertEquals(2, merged.size)
        assertEquals(first.startMs, merged[0].startMs)
        assertEquals(third.startMs, merged[1].startMs)
    }

    @Test
    fun `补空窗在首尾锚点间补齐连续日窗`() {
        // 红点：缺口日窗未占位，或补窗步长错位，本用例红。
        val first = splitter.containing(epoch(2026, 12, 6), StatsWindow.Type.DAY)
        val third = splitter.containing(epoch(2026, 12, 8), StatsWindow.Type.DAY)
        val filled = merger.fillEmpty(listOf(third, first), StatsWindow.Type.DAY, splitter)
        assertEquals(3, filled.size)
        assertEquals(epoch(2026, 12, 6), filled[0].startMs)
        assertEquals(epoch(2026, 12, 7), filled[1].startMs)
        assertEquals(epoch(2026, 12, 8), filled[2].startMs)
    }

    @Test
    fun `日标签月日格式`() {
        // 红点：日标签模板错位，本用例红。
        val day = splitter.containing(epoch(2026, 12, 6), StatsWindow.Type.DAY)
        assertEquals("12/6", labeler.label(day))
    }

    @Test
    fun `周标签带 ISO 周序与周一到周日区间`() {
        // 红点：周区间两端日期错位，或未带「第 N 周」前缀，本用例红。
        val week = splitter.containing(epoch(2026, 12, 7), StatsWindow.Type.WEEK)
        val weekLabel = labeler.label(week)
        assertTrue(weekLabel.startsWith("第 "))
        assertTrue(weekLabel.contains("周 · "))
        assertTrue(weekLabel.contains("12/7–12/13"))
    }

    @Test
    fun `月标签中文年月`() {
        // 红点：月标签丢年份或单位错位，本用例红。
        val month = splitter.containing(epoch(2026, 12, 15), StatsWindow.Type.MONTH)
        assertEquals("2026年12月", labeler.label(month))
    }
}
