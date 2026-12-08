package io.legado.app.core.host.reliefline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刻线压印单测：逐条对照派单判据，断言截面积、压穿标记、建议深与四态归类均为具体值——
 * 改坏优先级或阈值口径即变红。
 */
class RelieflineHostTest {

    private fun host() = RelieflineHost()

    @Test
    fun `valid gauge ready with empty copy`() {
        val h = host()
        val s = h.gauge(4, 6, 12, 1L)
        assertEquals(LineKind.None, s.kind)
        assertEquals("", s.copyKey)
        assertEquals("", s.suggestion)
        assertEquals(LineStage.Ready, h.stage())
    }

    @Test
    fun `groove area is width times depth`() {
        val h = host()
        val s = h.gauge(5, 7, 12, 1L)
        assertEquals(35L, s.grooveArea)
    }

    @Test
    fun `suggested depth two thirds of paper thickness`() {
        val h = host()
        val s = h.gauge(4, 6, 12, 1L)
        assertEquals(8, s.suggestedDepth)
    }

    @Test
    fun `suggested depth truncates remainder`() {
        val h = host()
        val s = h.gauge(4, 6, 13, 1L)
        assertEquals(8, s.suggestedDepth)
    }

    @Test
    fun `suggested depth zero for thin paper`() {
        val h = host()
        val s = h.gauge(4, 1, 1, 1L)
        assertEquals(0, s.suggestedDepth)
    }

    @Test
    fun `depth exactly two thirds does not pierce`() {
        val h = host()
        val s = h.gauge(4, 8, 12, 1L)
        assertFalse(s.pierce)
        assertEquals(LineStage.Ready, h.stage())
    }

    @Test
    fun `depth above two thirds pierces`() {
        val h = host()
        val s = h.gauge(4, 9, 12, 1L)
        assertTrue(s.pierce)
        assertEquals(LineKind.Pierce, s.kind)
        assertEquals("relief.line.pierce", s.copyKey)
        assertEquals(LineStage.Degraded, h.stage())
    }

    @Test
    fun `pierce boundary on odd thickness`() {
        val h = host()
        val sBelow = h.gauge(4, 6, 9, 1L)
        assertFalse(sBelow.pierce)
        val sAbove = host().gauge(4, 7, 9, 1L)
        assertTrue(sAbove.pierce)
    }

    @Test
    fun `line width zero returns empty copy key`() {
        val h = host()
        val s = h.gauge(0, 6, 12, 1L)
        assertEquals(LineKind.NoLine, s.kind)
        assertEquals("relief.line.noline", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(LineStage.Empty, h.stage())
    }

    @Test
    fun `press depth zero returns no press copy key`() {
        val h = host()
        val s = h.gauge(4, 0, 12, 1L)
        assertEquals(LineKind.NoPress, s.kind)
        assertEquals("relief.line.nopress", s.copyKey)
        assertEquals(LineStage.Degraded, h.stage())
    }

    @Test
    fun `paper thickness zero rejected as failed`() {
        val h = host()
        val s = h.gauge(4, 6, 0, 1L)
        assertEquals("paper thickness invalid", s.reason)
        assertEquals(LineStage.Failed, h.stage())
        // snapshot 计数字段为 Long，期望值用 Long 字面量比较，值不变。
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative paper thickness rejected`() {
        val h = host()
        val s = h.gauge(4, 6, -3, 1L)
        assertEquals("paper thickness invalid", s.reason)
        assertEquals(LineStage.Failed, h.stage())
    }

    @Test
    fun `negative line width rejected`() {
        val h = host()
        val s = h.gauge(-2, 6, 12, 1L)
        assertEquals("line width invalid", s.reason)
        assertEquals(LineStage.Failed, h.stage())
    }

    @Test
    fun `negative press depth rejected`() {
        val h = host()
        val s = h.gauge(4, -2, 12, 1L)
        assertEquals("press depth invalid", s.reason)
        assertEquals(LineStage.Failed, h.stage())
    }

    @Test
    fun `invalid paper wins over line zero`() {
        val h = host()
        val s = h.gauge(0, 6, -1, 1L)
        assertEquals("paper thickness invalid", s.reason)
        assertEquals(LineStage.Failed, h.stage())
    }

    @Test
    fun `line zero wins over pierce`() {
        val h = host()
        val s = h.gauge(0, 11, 12, 1L)
        assertEquals(LineKind.NoLine, s.kind)
        assertEquals("relief.line.noline", s.copyKey)
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.gauge(4, 6, 12, 1L)
        h.accept(LineEvent.Reset)
        assertEquals(LineStage.Empty, h.stage())
    }

    @Test
    fun `positive gauge ready again after bad input`() {
        val h = host()
        h.gauge(-1, 6, 12, 1L)
        val s = h.gauge(6, 5, 12, 1L)
        assertEquals(LineKind.None, s.kind)
        assertEquals(LineStage.Ready, h.stage())
    }

    @Test
    fun `stats counters and stamp concrete`() {
        val h = host()
        h.gauge(4, 6, 12, 1700000000001L)
        h.gauge(0, 6, 12, 1700000000002L)
        h.gauge(4, 0, 12, 1700000000003L)
        h.gauge(4, 9, 12, 1700000000004L)
        h.gauge(4, 6, -1, 1700000000005L)
        val snap = h.stats().snapshot()
        // snapshot 计数字段为 Long，期望值用 Long 字面量比较，值不变。
        assertEquals(5L, snap["gauges"])
        assertEquals(1L, snap["noLine"])
        assertEquals(1L, snap["noPress"])
        assertEquals(1L, snap["pierce"])
        assertEquals(1L, snap["invalid"])
        assertEquals(1700000000005L, snap["lastStamp"])
    }
}
