package io.legado.app.core.host.scrollsway

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摆动阻尼判定单测：逐条对照派单判据，断言均为具体值。
 * 文案键与建议为内置固定值，nowMs 由入参携带。
 */
class ScrollswayHostTest {

    @Test
    fun `fresh host starts empty with baseline placeholder`() {
        val h = ScrollswayHost()
        assertTrue(h.state is SwayHostState.Empty)
        assertEquals(SwayKind.Still, h.state.snap().kind)
        assertEquals("", h.state.snap().copyKey)
    }

    @Test
    fun `steady speed under threshold gives ready`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 500, damping = 200, nowMs = 61L))
        val s = h.state.snap()
        assertTrue(h.state is SwayHostState.Ready)
        assertEquals(800, s.retained)
        assertEquals(400, s.currentSpeed)
        assertFalse(s.overshoot)
        assertEquals(0, s.reboundFrames)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `speed over threshold gives overshoot degraded with frames`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 900, damping = 100, nowMs = 62L))
        val s = h.state.snap()
        assertTrue(h.state is SwayHostState.Degraded)
        // 阻尼 100、FULL=1000，retained=900；currentSpeed=speed×retained/FULL=900×0.9=810。
        assertEquals(810, s.currentSpeed)
        assertTrue(s.overshoot)
        assertEquals(1, s.reboundFrames)
        assertEquals("scroll.sway.overshoot", s.copyKey)
    }

    @Test
    fun `max speed with zero damping rebounds five frames`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 1000, damping = 0, nowMs = 63L))
        val s = h.state.snap()
        assertTrue(h.state is SwayHostState.Degraded)
        assertEquals(1000, s.currentSpeed)
        assertTrue(s.overshoot)
        assertEquals(5, s.reboundFrames)
    }

    @Test
    fun `zero speed gives still empty`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 0, damping = 0, nowMs = 64L))
        val s = h.state.snap()
        assertTrue(h.state is SwayHostState.Empty)
        assertEquals(SwayKind.Still, s.kind)
        assertEquals(0, s.currentSpeed)
        assertEquals("scroll.sway.still", s.copyKey)
    }

    @Test
    fun `speed exactly at threshold stays ready`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 1000, damping = 200, nowMs = 65L))
        val s = h.state.snap()
        assertTrue(h.state is SwayHostState.Ready)
        assertEquals(800, s.currentSpeed)
        assertFalse(s.overshoot)
    }

    @Test
    fun `negative speed enters invalid failed`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = -1, damping = 100, nowMs = 66L))
        assertTrue(h.state is SwayHostState.Failed)
        assertEquals(SwayKind.Invalid, h.state.snap().kind)
    }

    @Test
    fun `speed above full range enters invalid failed`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 1001, damping = 100, nowMs = 67L))
        assertTrue(h.state is SwayHostState.Failed)
    }

    @Test
    fun `negative damping enters invalid failed`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 500, damping = -3, nowMs = 68L))
        assertTrue(h.state is SwayHostState.Failed)
    }

    @Test
    fun `damping above full range enters invalid failed`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 500, damping = 1001, nowMs = 69L))
        assertTrue(h.state is SwayHostState.Failed)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `max speed current speed caps at full`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 1000, damping = 0, nowMs = 70L))
        assertEquals(1000, h.state.snap().currentSpeed)
    }

    @Test
    fun `data missing enters failed with recorded reason`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.DataMissing("摆动参数尚未加载"))
        val s = h.state.snap()
        assertTrue(h.state is SwayHostState.Failed)
        assertEquals("摆动参数尚未加载", s.reason)
        assertEquals(SwayMark.INVALID, h.mark)
    }

    @Test
    fun `reset returns to empty baseline`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 500, damping = 200, nowMs = 71L))
        h.dispatch(SwayEvent.Reset)
        assertTrue(h.state is SwayHostState.Empty)
        assertEquals(SwayKind.Still, h.state.snap().kind)
    }

    @Test
    fun `stats snapshot carries six stable keys`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 500, damping = 200, nowMs = 72L))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["evaluateCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `non overshoot rebound frames stay zero`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 500, damping = 200, nowMs = 73L))
        assertEquals(0, h.state.snap().reboundFrames)
    }

    @Test
    fun `overshoot carries two built in suggestions`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 900, damping = 100, nowMs = 74L))
        assertEquals(2, h.state.snap().suggestions.size)
    }

    @Test
    fun `full damping drops current speed to still`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = 500, damping = 1000, nowMs = 75L))
        val s = h.state.snap()
        assertTrue(h.state is SwayHostState.Empty)
        assertEquals(0, s.currentSpeed)
        assertEquals(0, s.retained)
    }

    @Test
    fun `invalid state carries two built in suggestions`() {
        val h = ScrollswayHost()
        h.dispatch(SwayEvent.Evaluate(speed = -1, damping = 100, nowMs = 76L))
        assertEquals(2, h.state.snap().suggestions.size)
    }

    private fun SwayHostState.snap(): SwaySnapshot = when (this) {
        is SwayHostState.Ready -> snapshot
        is SwayHostState.Degraded -> snapshot
        is SwayHostState.Empty -> snapshot
        is SwayHostState.Failed -> snapshot
    }
}
