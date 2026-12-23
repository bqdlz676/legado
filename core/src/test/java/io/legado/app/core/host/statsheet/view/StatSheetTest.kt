package io.legado.app.core.host.statsheet.view

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 展示行层单测：空态占位、环比兜底与方向、字数时长格式化（纯 JVM，只用 org.junit）。
 *
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class StatSheetTest {

    @Test
    fun `空态表单行暂无记录全零持平`() {
        // 红点：空态返空列表让页面自判，或占位行非全零，本用例红。
        val sheet = StatSheet.empty()
        assertEquals(1, sheet.rows.size)
        val row = sheet.rows[0]
        assertEquals("暂无记录", row.label)
        assertEquals(0, row.chars)
        assertEquals(0L, row.durationMs)
        assertEquals(0, row.pageTurns)
        assertEquals(0.0, row.trendPercent, 1e-9)
        assertEquals(TrendDirection.FLAT, row.direction)
    }

    @Test
    fun `上期为零百分比兜底方向仍按差值`() {
        // 红点：上期为 0 时除零崩溃，或方向一并丢失，本用例红。
        val up = TrendCalc.trend(5, 0)
        assertEquals(0.0, up.percent, 1e-9)
        assertEquals(TrendDirection.UP, up.direction)
        val flat = TrendCalc.trend(0, 0)
        assertEquals(0.0, flat.percent, 1e-9)
        assertEquals(TrendDirection.FLAT, flat.direction)
    }

    @Test
    fun `环比百分比区分上升与下降`() {
        // 红点：百分比口径错位，或下降方向判反，本用例红。
        val up = TrendCalc.trend(150, 100)
        assertEquals(50.0, up.percent, 1e-9)
        assertEquals(TrendDirection.UP, up.direction)
        val down = TrendCalc.trend(50, 100)
        assertEquals(-50.0, down.percent, 1e-9)
        assertEquals(TrendDirection.DOWN, down.direction)
    }

    @Test
    fun `字数过万折万不足万出原数负数兜底`() {
        // 红点：未过万也折万，或过万小数位错位，本用例红。
        assertEquals("9999", StatFormat.count(9999))
        assertEquals("1.2万", StatFormat.count(12_345))
        assertEquals("0", StatFormat.count(-3))
    }

    @Test
    fun `时长纯中文单位零值与负数兜底`() {
        // 红点：出现 h/min/s 字母单位，或负数 / 零值文案错位，本用例红。
        assertEquals("1时1分1秒", StatFormat.duration(3_661_000L))
        assertEquals("1分5秒", StatFormat.duration(65_000L))
        assertEquals("5秒", StatFormat.duration(5_000L))
        assertEquals("0秒", StatFormat.duration(0L))
        assertEquals("0秒", StatFormat.duration(-1_000L))
        assertTrue(StatFormat.duration(3_661_000L).none { it in "hms" })
    }
}
