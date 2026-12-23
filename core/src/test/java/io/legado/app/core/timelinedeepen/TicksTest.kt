package io.legado.app.core.timelinedeepen

import io.legado.app.core.timelinedeepen.ticks.MarkRole
import io.legado.app.core.timelinedeepen.ticks.TickUnit
import io.legado.app.core.timelinedeepen.ticks.TicksEngine
import io.legado.app.core.timelinedeepen.ticks.TicksPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * timelinedeepen/ticks 单测（纯 JVM，只用 org.junit）。
 * 覆盖：参数 / 区间非法、短段选年、十年档向下对齐、首尾强制包含、超限升档、
 * 负数对齐、同年份去重、时间戳回传。
 */
class TicksTest {

    @Test
    fun `刻度上限小于2判参数非法`() {
        val plan = TicksEngine.plan(722, 730, maxMarks = 1, nowMs = 7)
        assertTrue(plan is TicksPlan.InvalidParameter)
    }

    @Test
    fun `起止同年判区间非法`() {
        val plan = TicksEngine.plan(722, 722, maxMarks = 10, nowMs = 7)
        assertTrue(plan is TicksPlan.InvalidInterval)
    }

    @Test
    fun `区间倒置判区间非法`() {
        val plan = TicksEngine.plan(730, 722, maxMarks = 10, nowMs = 7)
        assertTrue(plan is TicksPlan.InvalidInterval)
    }

    @Test
    fun `短区间逐年选档且首尾在内`() {
        val plan = TicksEngine.plan(722, 730, maxMarks = 20, nowMs = 7)
        val success = plan as TicksPlan.Success
        assertEquals(TickUnit.YEAR, success.unit)
        assertEquals(9, success.actualCount)
        assertEquals(722, success.marks.first().year)
        assertEquals(MarkRole.START, success.marks.first().role)
        assertEquals(730, success.marks.last().year)
        assertEquals(MarkRole.END, success.marks.last().role)
    }

    @Test
    fun `十年档内点向下对齐且不越出起点`() {
        val plan = TicksEngine.plan(722, 815, maxMarks = 20, nowMs = 7)
        val success = plan as TicksPlan.Success
        assertEquals(TickUnit.DECADE, success.unit)
        val years = success.marks.map { it.year }
        assertTrue(years.contains(730))
        assertFalse(years.contains(720))
        assertEquals(MarkRole.REGULAR, success.marks.first { it.year == 730 }.role)
    }

    @Test
    fun `终点未对齐仍强制落尾刻`() {
        val plan = TicksEngine.plan(722, 815, maxMarks = 20, nowMs = 7)
        val success = plan as TicksPlan.Success
        assertEquals(815, success.marks.last().year)
        assertEquals(MarkRole.END, success.marks.last().role)
    }

    @Test
    fun `刻度超限自动升档到百年`() {
        val plan = TicksEngine.plan(0, 3000, maxMarks = 5, nowMs = 7)
        val success = plan as TicksPlan.Success
        assertEquals(TickUnit.CENTURY, success.unit)
        assertEquals(0, success.marks.first().year)
        assertEquals(3000, success.marks.last().year)
    }

    @Test
    fun `负数年份向下对齐到更小十年`() {
        val plan = TicksEngine.plan(-722, -690, maxMarks = 20, nowMs = 7)
        val success = plan as TicksPlan.Success
        assertEquals(TickUnit.DECADE, success.unit)
        val years = success.marks.map { it.year }
        assertTrue(years.contains(-720))
        assertFalse(years.contains(-730))
        assertEquals(-722, success.marks.first().year)
        assertEquals(-690, success.marks.last().year)
    }

    @Test
    fun `首尾与内点同年份去重不重影`() {
        val plan = TicksEngine.plan(720, 730, maxMarks = 5, nowMs = 7)
        val success = plan as TicksPlan.Success
        assertEquals(2, success.actualCount)
        assertEquals(MarkRole.START, success.marks.first().role)
        assertEquals(MarkRole.END, success.marks.last().role)
    }

    @Test
    fun `回执时间戳原样回传`() {
        val plan = TicksEngine.plan(722, 730, maxMarks = 20, nowMs = 4242)
        assertEquals(4242L, (plan as TicksPlan.Success).recordedAtMs)
    }
}
