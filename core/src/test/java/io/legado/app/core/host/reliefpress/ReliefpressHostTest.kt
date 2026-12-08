package io.legado.app.core.host.reliefpress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压力压印单测：逐条对照派单判据，断言成型度、过压标记、建议压力与四态归类均为具体值——
 * 改坏优先级或阈值口径即变红。
 */
class ReliefpressHostTest {

    private fun host() = ReliefpressHost()

    @Test
    fun `valid medium paper ready with empty copy`() {
        val h = host()
        val s = h.gauge(500, 1, 1L)
        assertEquals(PressKind.None, s.kind)
        assertEquals("", s.copyKey)
        assertEquals("", s.suggestion)
        assertEquals(PressStage.Ready, h.stage())
    }

    @Test
    fun `medium paper keeps formability equal pressure`() {
        val h = host()
        val s = h.gauge(500, 1, 1L)
        assertEquals(500, s.formability)
        assertEquals(720, s.suggestedPressure)
        assertFalse(s.overPressure)
    }

    @Test
    fun `soft paper reduces formability`() {
        val h = host()
        val s = h.gauge(500, 0, 1L)
        assertEquals(400, s.formability)
        assertEquals(900, s.suggestedPressure)
    }

    @Test
    fun `hard paper raises formability`() {
        val h = host()
        val s = h.gauge(500, 2, 1L)
        assertEquals(550, s.formability)
        assertEquals(654, s.suggestedPressure)
    }

    @Test
    fun `hard paper formability clamps at one thousand`() {
        val h = host()
        val s = h.gauge(1000, 2, 1L)
        assertEquals(1000, s.formability)
    }

    @Test
    fun `pressure eight eighty not over`() {
        val h = host()
        val s = h.gauge(880, 1, 1L)
        assertFalse(s.overPressure)
        assertEquals(PressStage.Ready, h.stage())
    }

    @Test
    fun `pressure eight eighty one over`() {
        val h = host()
        val s = h.gauge(881, 1, 1L)
        assertTrue(s.overPressure)
        assertEquals(PressKind.Over, s.kind)
        assertEquals("relief.press.over", s.copyKey)
        assertEquals(PressStage.Degraded, h.stage())
    }

    @Test
    fun `high pressure over copy key concrete`() {
        val h = host()
        val s = h.gauge(950, 1, 1L)
        assertTrue(s.overPressure)
        assertTrue(s.suggestion.isNotEmpty())
    }

    @Test
    fun `zero pressure returns no pressure copy key`() {
        val h = host()
        val s = h.gauge(0, 1, 1L)
        assertEquals(PressKind.NoPressure, s.kind)
        assertEquals("relief.press.nopressure", s.copyKey)
        assertEquals(PressStage.Empty, h.stage())
    }

    @Test
    fun `negative pressure rejected`() {
        val h = host()
        val s = h.gauge(-1, 1, 1L)
        assertEquals("pressure out of range", s.reason)
        assertEquals(PressStage.Failed, h.stage())
        // snapshot 计数字段为 Long，期望值用 Long 字面量比较，值不变。
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `pressure above one thousand rejected`() {
        val h = host()
        val s = h.gauge(1001, 1, 1L)
        assertEquals("pressure out of range", s.reason)
        assertEquals(PressStage.Failed, h.stage())
    }

    @Test
    fun `unknown paper kind rejected`() {
        val h = host()
        val s = h.gauge(500, 3, 1L)
        assertEquals("paper kind invalid", s.reason)
        assertEquals(PressStage.Failed, h.stage())
    }

    @Test
    fun `negative paper kind rejected`() {
        val h = host()
        val s = h.gauge(500, -1, 1L)
        assertEquals("paper kind invalid", s.reason)
        assertEquals(PressStage.Failed, h.stage())
    }

    @Test
    fun `invalid pressure wins over unknown paper`() {
        val h = host()
        val s = h.gauge(-1, 3, 1L)
        assertEquals("pressure out of range", s.reason)
        assertEquals(PressStage.Failed, h.stage())
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.gauge(500, 1, 1L)
        h.accept(PressEvent.Reset)
        assertEquals(PressStage.Empty, h.stage())
    }

    @Test
    fun `ready again after bad input`() {
        val h = host()
        h.gauge(1001, 1, 1L)
        val s = h.gauge(600, 2, 1L)
        assertEquals(PressKind.None, s.kind)
        assertEquals(PressStage.Ready, h.stage())
    }

    @Test
    fun `stats counters and stamp concrete`() {
        val h = host()
        h.gauge(500, 1, 1700000000001L)
        h.gauge(0, 1, 1700000000002L)
        h.gauge(950, 1, 1700000000003L)
        h.gauge(-1, 1, 1700000000004L)
        val snap = h.stats().snapshot()
        // snapshot 计数字段为 Long，期望值用 Long 字面量比较，值不变。
        assertEquals(4L, snap["gauges"])
        assertEquals(1L, snap["noPressure"])
        assertEquals(1L, snap["over"])
        assertEquals(1L, snap["invalid"])
        assertEquals(1700000000004L, snap["lastStamp"])
    }
}
