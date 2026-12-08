package io.legado.app.core.host.dotstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 点距净距单测：逐条对照派单判据，断言净距、粘连标记、建议点径与四态归类均为具体值——
 * 改坏阈值或建议口径即变红。
 */
class DotstepHostTest {

    private fun host() = DotstepHost()

    @Test
    fun `ready step has empty copy`() {
        val h = host()
        val s = h.gauge(30, 10, 1L)
        assertEquals(StepKind.None, s.kind)
        assertEquals("", s.copyKey)
        assertEquals("", s.suggestion)
        assertEquals(StepStage.Ready, h.stage())
    }

    @Test
    fun `net gap is pitch minus diameter`() {
        val h = host()
        val s = h.gauge(30, 10, 1L)
        assertEquals(20, s.netGap)
    }

    @Test
    fun `gap of one does not touch`() {
        val h = host()
        val s = h.gauge(30, 29, 1L)
        assertEquals(1, s.netGap)
        assertFalse(s.touching)
        assertEquals(StepStage.Ready, h.stage())
    }

    @Test
    fun `gap of zero touches`() {
        val h = host()
        val s = h.gauge(30, 30, 1L)
        assertEquals(0, s.netGap)
        assertTrue(s.touching)
        assertEquals(StepKind.Touched, s.kind)
        assertEquals("dotstep.touch", s.copyKey)
        assertEquals(StepStage.Degraded, h.stage())
    }

    @Test
    fun `negative gap touches`() {
        val h = host()
        val s = h.gauge(30, 35, 1L)
        assertEquals(-5, s.netGap)
        assertTrue(s.touching)
    }

    @Test
    fun `suggested diameter keeps two net units`() {
        val h = host()
        val s = h.gauge(30, 10, 1L)
        assertEquals(28, s.suggestedDiameter)
    }

    @Test
    fun `suggested diameter floors at zero`() {
        val h = host()
        val s = h.gauge(1, 0, 1L)
        assertEquals(0, s.suggestedDiameter)
    }

    @Test
    fun `zero pitch returns empty key`() {
        val h = host()
        val s = h.gauge(0, 10, 1L)
        assertEquals(StepKind.Empty, s.kind)
        assertEquals("dotstep.empty.pitch", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(StepStage.Empty, h.stage())
    }

    @Test
    fun `zero diameter returns no dot degraded`() {
        val h = host()
        val s = h.gauge(30, 0, 1L)
        assertEquals(StepKind.NoDot, s.kind)
        assertEquals("dotstep.nodot", s.copyKey)
        assertEquals(StepStage.Degraded, h.stage())
    }

    @Test
    fun `negative pitch rejected`() {
        val h = host()
        val s = h.gauge(-1, 10, 1L)
        assertEquals("step parameter invalid", s.reason)
        assertEquals(StepStage.Failed, h.stage())
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative diameter rejected`() {
        val h = host()
        val s = h.gauge(30, -2, 1L)
        assertEquals("step parameter invalid", s.reason)
        assertEquals(StepStage.Failed, h.stage())
    }

    @Test
    fun `no dot wins over touched`() {
        val h = host()
        val s = h.gauge(30, 0, 1L)
        assertEquals(StepKind.NoDot, s.kind)
        assertEquals("dotstep.nodot", s.copyKey)
    }

    @Test
    fun `empty wins over no dot`() {
        val h = host()
        val s = h.gauge(0, 0, 1L)
        assertEquals(StepKind.Empty, s.kind)
        assertEquals("dotstep.empty.pitch", s.copyKey)
    }

    @Test
    fun `invalid wins over empty`() {
        val h = host()
        val s = h.gauge(-1, 0, 1L)
        assertEquals("step parameter invalid", s.reason)
        assertEquals(StepStage.Failed, h.stage())
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.gauge(30, 10, 1L)
        h.accept(StepEvent.Reset)
        assertEquals(StepStage.Empty, h.stage())
    }

    @Test
    fun `ready again after bad input`() {
        val h = host()
        h.gauge(-1, 10, 1L)
        val s = h.gauge(30, 10, 1L)
        assertEquals(StepKind.None, s.kind)
        assertEquals(StepStage.Ready, h.stage())
    }

    @Test
    fun `stats counters and stamp concrete`() {
        val h = host()
        h.gauge(30, 10, 1700000000001L)
        h.gauge(0, 10, 1700000000002L)
        h.gauge(30, 0, 1700000000003L)
        h.gauge(30, 30, 1700000000004L)
        h.gauge(-1, 10, 1700000000005L)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（DotstepStats:32）
        assertEquals(5L, snap["gauges"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["noDot"])
        assertEquals(1L, snap["touched"])
        assertEquals(1L, snap["invalid"])
        assertEquals(1700000000005L, snap["lastStamp"])
    }

    // 对账 · 复位只清轨迹，累计检查次数与最近时间戳保留。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.gauge(30, 10, 7L)
        h.accept(StepEvent.Reset)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["gauges"])
        assertEquals(7L, snap["lastStamp"])
    }

    // 对账 · 粘连件仍给出保两净距的建议点径，粘连计数进统计。
    @Test
    fun `touched suggested diameter and touched count`() {
        val h = host()
        val s = h.gauge(30, 30, 1L)
        assertEquals(28, s.suggestedDiameter)
        assertEquals(1L, h.stats().snapshot()["touched"])
    }
}
