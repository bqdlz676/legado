package io.legado.app.core.host.heatgrid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HeatGridHost] 与 [HeatGridStats] 单测（纯 JVM，只用 org.junit）。
 * 断言回源：列 0..6、行向下取整；月份区间左闭右开；四态不许 null。
 */
class HeatGridHostTest {

    private val host = HeatGridHost()

    @Test
    fun `偏移 0 归一为 0`() {
        assertEquals(0, host.normalizeOffset(0))
    }

    @Test
    fun `偏移 7 回绕为 0`() {
        assertEquals(0, host.normalizeOffset(7))
    }

    @Test
    fun `负偏移 -1 回绕为 6`() {
        assertEquals(6, host.normalizeOffset(-1))
    }

    @Test
    fun `偏移 -8 回绕为 6`() {
        assertEquals(6, host.normalizeOffset(-8))
    }

    @Test
    fun `日序 0 列号 0`() {
        assertEquals(0, host.columnOf(0, 0))
    }

    @Test
    fun `日序 6 列号 6`() {
        assertEquals(6, host.columnOf(6, 0))
    }

    @Test
    fun `日序 7 回到列号 0`() {
        assertEquals(0, host.columnOf(7, 0))
    }

    @Test
    fun `偏移 1 时日序 0 落列 1`() {
        assertEquals(1, host.columnOf(0, 1))
    }

    @Test
    fun `行号 日序 0 为第 0 周`() {
        assertEquals(0, host.rowOf(0, 0))
    }

    @Test
    fun `行号 日序 6 仍为第 0 周`() {
        assertEquals(0, host.rowOf(6, 0))
    }

    @Test
    fun `行号 日序 7 为第 1 周`() {
        assertEquals(1, host.rowOf(7, 0))
    }

    @Test
    fun `月份区间内判定为在月`() {
        assertTrue(host.isInMonth(9, 7, 5))
    }

    @Test
    fun `月份之前判定为不在月`() {
        assertFalse(host.isInMonth(6, 7, 5))
    }

    @Test
    fun `月份之后判定为不在月`() {
        assertFalse(host.isInMonth(12, 7, 5))
    }

    @Test
    fun `长度为 0 的月份一律不在月`() {
        assertFalse(host.isInMonth(3, 0, 0))
    }

    @Test
    fun `月初首日在月内`() {
        assertTrue(host.isInMonth(7, 7, 5))
    }

    @Test
    fun `月末次日不在月内左闭右开`() {
        assertFalse(host.isInMonth(12, 7, 5))
    }

    /** 月末最后一天在月内（闭端）：start+length-1=11，区间 [7,12) 含 11。 */
    @Test
    fun `月末最后一天在月内左闭右开`() {
        assertTrue(host.isInMonth(11, 7, 5))
    }

    @Test
    fun `月内日期解析为 Ready`() {
        val m = host.resolve(9, 0, 7, 5, 1000L)
        assertEquals(HeatGridState.Ready, m.state)
        assertTrue(m.inCurrentMonth)
        assertEquals(2, m.column)
        assertEquals(1, m.row)
        assertEquals(1, m.weekIndex)
    }

    @Test
    fun `月外日期解析为 Degraded`() {
        val m = host.resolve(20, 0, 7, 5, 1000L)
        assertEquals(HeatGridState.Degraded, m.state)
        assertFalse(m.inCurrentMonth)
    }

    @Test
    fun `月份长度 0 解析为 Empty`() {
        val m = host.resolve(3, 0, 0, 0, 1000L)
        assertEquals(HeatGridState.Empty, m.state)
        assertEquals(-1, m.row)
    }

    @Test
    fun `负日序解析为 Failed`() {
        val m = host.resolve(-1, 0, 7, 5, 1000L)
        assertEquals(HeatGridState.Failed, m.state)
    }

    @Test
    fun `负月起点解析为 Failed`() {
        val m = host.resolve(3, 0, -1, 5, 1000L)
        assertEquals(HeatGridState.Failed, m.state)
    }

    @Test
    fun `nowMs 为负解析为 Failed`() {
        val m = host.resolve(3, 0, 7, 5, -1L)
        assertEquals(HeatGridState.Failed, m.state)
    }

    @Test
    fun `偏移归一后列号周序号一致`() {
        val m = host.resolve(10, 2, 7, 5, 1000L)
        assertEquals(m.column, host.columnOf(10, 2))
        assertEquals(m.row, m.weekIndex)
    }

    @Test
    fun `汇总月内月外计数与行跨度`() {
        val cells = listOf(
            host.resolve(7, 0, 7, 5, 1L),
            host.resolve(9, 0, 7, 5, 1L),
            host.resolve(20, 0, 7, 5, 1L),
        )
        val s = HeatGridSummary.summarize(cells, listOf(0, 6))
        assertEquals(3, s.total)
        assertEquals(2, s.inMonthCount)
        assertEquals(1, s.outsideMonthCount)
        // day=7、9 落在月内为 Ready，day=20 在月外为 Degraded（Host.kt:55-56）
        assertEquals(2, s.readyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.minRow)
        assertEquals(2, s.maxRow)
        assertEquals(2, s.rowCount)
    }

    @Test
    fun `汇总周末列计数`() {
        val cells = listOf(
            host.resolve(7, 0, 7, 5, 1L),
            host.resolve(13, 0, 7, 5, 1L),
            host.resolve(9, 0, 7, 5, 1L),
        )
        assertEquals(2, HeatGridSummary.summarize(cells, listOf(0, 6)).weekendCount)
    }

    @Test
    fun `空集汇总行跨度归零`() {
        val s = HeatGridSummary.summarize(emptyList<HeatGridModel>(), listOf(0, 6))
        assertEquals(0, s.total)
        assertEquals(0, s.rowCount)
        assertEquals(0, s.weekendCount)
    }

    // 边界 · 月份长度为负解析为 Failed。
    @Test
    fun `negative month length enters failed`() {
        val m = host.resolve(3, 0, 7, -1, 1000L)
        assertEquals(HeatGridState.Failed, m.state)
    }

    // 对账 · Empty 与 Failed 各自入桶，合计总数守恒。
    @Test
    fun `empty and failed buckets counted separately`() {
        val cells = listOf(
            host.resolve(3, 0, 0, 0, 1L),
            host.resolve(-1, 0, 7, 5, 1L),
        )
        val s = HeatGridSummary.summarize(cells, listOf(0, 6))
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.failedCount)
        assertEquals(2, s.total)
    }

    // 全坏批次（Empty+Failed）无有效行：行跨度归零，minRow/maxRow 为空态 0，坏行 -1 不进跨度。
    @Test
    fun `全坏批次行跨度归零`() {
        val cells = listOf(
            host.resolve(3, 0, 0, 0, 1L),
            host.resolve(-1, 0, 7, 5, 1L),
        )
        val s = HeatGridSummary.summarize(cells, listOf(0, 6))
        assertEquals(0, s.rowCount)
        assertEquals(0, s.minRow)
        assertEquals(0, s.maxRow)
    }
}
