package io.legado.app.core.readingdeepen

import io.legado.app.core.readingdeepen.widow.WidowLine
import io.legado.app.core.readingdeepen.widow.WidowSqueezer
import io.legado.app.core.readingdeepen.widow.WidowTrace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingdeepen/widow 单测（纯 JVM，只用 org.junit）。
 * 覆盖：空表 / 容量非法 / 空串行、末行多字不触发、末行一字回溯挤压、挤压守恒、
 * 前一行满保留原样、单行无前一行、留痕字段与失败原因、时间戳回传。
 */
class WidowTest {

    private fun line(index: Int, text: String) = WidowLine(index, text)

    @Test
    fun `空行表判 invalid 计数归零`() {
        val report = WidowSqueezer.squeeze(emptyList(), capacity = 4, nowMs = 100)
        assertTrue(report.invalid)
        assertTrue(report.lines.isEmpty())
        assertEquals(0, report.charCountBefore)
        assertEquals(0, report.charCountAfter)
        assertTrue(report.charCountPreserved)
    }

    @Test
    fun `容量非正判 invalid`() {
        val report = WidowSqueezer.squeeze(listOf(line(0, "春"), line(1, "天")), capacity = 0, nowMs = 200)
        assertTrue(report.invalid)
        assertEquals(200, report.recordedAtMs)
    }

    @Test
    fun `末行多字不触发孤行`() {
        val report = WidowSqueezer.squeeze(listOf(line(0, "春天"), line(1, "来了")), capacity = 8, nowMs = 300)
        assertFalse(report.squeezed)
        assertEquals(2, report.lines.size)
        val trace = report.traces.filterIsInstance<WidowTrace.NoWidow>().firstOrNull()
        assertTrue(trace != null && trace.lastLineChars == 2)
    }

    @Test
    fun `末行一字回溯挤入前一行且字数守恒`() {
        val report = WidowSqueezer.squeeze(listOf(line(0, "春天"), line(1, "来")), capacity = 6, nowMs = 400)
        assertTrue(report.squeezed)
        assertEquals(1, report.lines.size)
        assertEquals("春天来", report.lines[0])
        assertEquals(3, report.charCountBefore)
        assertEquals(3, report.charCountAfter)
        assertTrue(report.charCountPreserved)
    }

    @Test
    fun `前一行已满保留原样`() {
        val report = WidowSqueezer.squeeze(listOf(line(0, "春天"), line(1, "来")), capacity = 4, nowMs = 500)
        assertFalse(report.squeezed)
        assertEquals(2, report.lines.size)
        assertTrue(report.traces.any { it is WidowTrace.KeepOriginalFailed })
    }

    @Test
    fun `单行一字无前一行可回溯`() {
        val report = WidowSqueezer.squeeze(listOf(line(0, "来")), capacity = 4, nowMs = 600)
        assertFalse(report.squeezed)
        val trace = report.traces.filterIsInstance<WidowTrace.KeepOriginalFailed>().firstOrNull()
        assertTrue(trace != null && trace.reason.contains("无前一行"))
    }

    @Test
    fun `挤压成功留痕带被移动字与前一行号`() {
        val report = WidowSqueezer.squeeze(listOf(line(0, "春天"), line(1, "来")), capacity = 6, nowMs = 700)
        val trace = report.traces.filterIsInstance<WidowTrace.SqueezedBack>().firstOrNull()
        assertNotNull(trace)
        assertEquals('来', trace!!.char)
        assertEquals(0, trace.prevLineIndex)
        assertEquals(1, trace.movedFromLine)
    }

    @Test
    fun `失败原因非空且时间戳回传`() {
        val report = WidowSqueezer.squeeze(listOf(line(0, "春天"), line(1, "来")), capacity = 4, nowMs = 800)
        val trace = report.traces.filterIsInstance<WidowTrace.KeepOriginalFailed>().firstOrNull()
        assertTrue(trace != null && trace.reason.isNotBlank())
        assertEquals(800, report.recordedAtMs)
    }

    @Test
    fun `空串行判 invalid`() {
        val report = WidowSqueezer.squeeze(listOf(line(0, "春"), line(1, "")), capacity = 4, nowMs = 900)
        assertTrue(report.invalid)
        assertTrue(report.traces.any { it is WidowTrace.InvalidInput })
    }

    @Test
    fun `两字 ASCII 末行不触发`() {
        val report = WidowSqueezer.squeeze(listOf(line(0, "AB"), line(1, "CD")), capacity = 4, nowMs = 1000)
        assertFalse(report.squeezed)
        assertTrue(report.traces.any { it is WidowTrace.NoWidow })
    }
}
