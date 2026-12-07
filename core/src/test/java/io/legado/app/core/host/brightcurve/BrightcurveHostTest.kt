package io.legado.app.core.host.brightcurve

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 亮度曲线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 全程整数口径，无浮点容差。
 */
class BrightcurveHostTest {

    private fun host() = BrightcurveHost()

    @Test
    fun `initial state is empty sentinel with zero screen`() {
        val h = host()
        assertEquals(BrightcurveStage.Empty, h.stage)
        assertEquals(0, h.state.ambient)
        assertEquals(0, h.state.screen)
        assertFalse(h.state.boosted)
        assertEquals("", h.reason)
    }

    @Test
    fun `dark end ambient zero holds floor boost and marks boosted`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 20))
        h.dispatch(BrightcurveEvent.SetAmbient(0))
        assertEquals(6, h.state.screen)
        assertTrue(h.state.boosted)
        assertEquals(BrightcurveMark.BOOSTED, h.lastMark)
        assertEquals(BrightcurveStage.Ready, h.stage)
    }

    @Test
    fun `dark segment midpoint lifts above ambient`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 20))
        h.dispatch(BrightcurveEvent.SetAmbient(10))
        assertEquals(13, h.state.screen)
        assertTrue(h.state.boosted)
    }

    @Test
    fun `knee boundary maps straight to knee value`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 20))
        h.dispatch(BrightcurveEvent.SetAmbient(20))
        assertEquals(20, h.state.screen)
        assertFalse(h.state.boosted)
        assertEquals(BrightcurveMark.PLAIN, h.lastMark)
    }

    @Test
    fun `light segment passes ambient straight through`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 20))
        h.dispatch(BrightcurveEvent.SetAmbient(50))
        assertEquals(50, h.state.screen)
        assertFalse(h.state.boosted)
        assertEquals(BrightcurveStage.Ready, h.stage)
    }

    @Test
    fun `max ambient maps to full screen`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 20))
        h.dispatch(BrightcurveEvent.SetAmbient(100))
        assertEquals(100, h.state.screen)
        assertFalse(h.state.boosted)
    }

    @Test
    fun `ambient above upper bound clamps to one hundred`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 20))
        h.dispatch(BrightcurveEvent.SetAmbient(200))
        assertEquals(100, h.state.screen)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BrightcurveMark.CLAMPED, h.lastMark)
        assertEquals(BrightcurveStage.Degraded, h.stage)
    }

    @Test
    fun `ambient below lower bound clamps to zero and keeps floor`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 20))
        h.dispatch(BrightcurveEvent.SetAmbient(-5))
        assertEquals(6, h.state.screen)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BrightcurveStage.Degraded, h.stage)
    }

    @Test
    fun `floor boost above upper bound fails with reason`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(20, 40))
        assertEquals(BrightcurveStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `knee below lower bound fails`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 3))
        assertEquals(BrightcurveStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `floor boost not below knee fails`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 6))
        assertEquals(BrightcurveStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `failed stage rejects later ambient events`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(20, 40))
        h.dispatch(BrightcurveEvent.SetAmbient(40))
        assertEquals(BrightcurveStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 20))
        h.dispatch(BrightcurveEvent.SetAmbient(77))
        h.dispatch(BrightcurveEvent.Reset)
        assertEquals(BrightcurveStage.Empty, h.stage)
        assertEquals(0, h.state.ambient)
        assertEquals(0, h.state.screen)
        assertFalse(h.state.boosted)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(BrightcurveEvent.SetParams(6, 20))
        h.dispatch(BrightcurveEvent.SetAmbient(200))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = BrightcurveStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
