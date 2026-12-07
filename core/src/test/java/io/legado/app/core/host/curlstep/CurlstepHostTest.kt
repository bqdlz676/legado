package io.legado.app.core.host.curlstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 螭龙卷身卷距配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CurlstepHostTest {

    private fun host() = CurlstepHost()

    private fun inspect(h: CurlstepHost, drop: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(diameterDrop = drop, lineWidth = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `clear gap resolves ready`() {
        val h = host()
        inspect(h, 10, 4)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.gap)
        assertFalse(h.state.stuck)
        assertEquals(10, h.state.suggestedDrop)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("curlstep-ready", h.state.messageKey)
        assertEquals("curlstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `equal drop and width sticks`() {
        val h = host()
        inspect(h, 4, 4)
        assertFalse(h.state.resolved)
        assertEquals(0, h.state.gap)
        assertTrue(h.state.stuck)
        assertEquals(6, h.state.suggestedDrop)
        assertEquals(StepReason.STUCK, h.state.reason)
        assertEquals("curlstep-stuck", h.state.messageKey)
        assertEquals("curlstep-advice-widen-drop", h.state.adviceKey)
        assertEquals(StepMark.STUCK, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `drop below width sticks with negative gap`() {
        val h = host()
        inspect(h, 3, 4)
        assertEquals(-1, h.state.gap)
        assertTrue(h.state.stuck)
        assertEquals(6, h.state.suggestedDrop)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `drop one above width stays ready`() {
        val h = host()
        inspect(h, 5, 4)
        assertEquals(1, h.state.gap)
        assertFalse(h.state.stuck)
        assertEquals(5, h.state.suggestedDrop)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `zero drop reports empty key`() {
        val h = host()
        inspect(h, 0, 4)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.DROP_ZERO, h.state.reason)
        assertEquals("curlstep-drop-zero", h.state.messageKey)
        assertEquals("curlstep-advice-set-drop", h.state.adviceKey)
        assertEquals(StepMark.DROP_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(-4, h.state.gap)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero width reports empty key`() {
        val h = host()
        inspect(h, 10, 0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.WIDTH_ZERO, h.state.reason)
        assertEquals("curlstep-width-zero", h.state.messageKey)
        assertEquals("curlstep-advice-set-width", h.state.adviceKey)
        assertEquals(StepMark.WIDTH_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(10, h.state.gap)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative drop fails`() {
        val h = host()
        inspect(h, -1, 4)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("curlstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 10, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 10, 4)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 10, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["stuckCount"])
    }

    @Test
    fun `stuck counters accumulate across inspects`() {
        val h = host()
        inspect(h, 4, 4)
        inspect(h, 3, 4)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.stuckCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 10, 4)
        inspect(h, -2, 1)
        assertTrue(h.state.resolved)
        assertEquals(10, h.state.diameterDrop)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `suggested drop echoes original when ready`() {
        val h = host()
        inspect(h, 7, 3)
        assertEquals(4, h.state.gap)
        assertFalse(h.state.stuck)
        assertEquals(7, h.state.suggestedDrop)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 10, 4)
        inspect(h, 4, 4)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
