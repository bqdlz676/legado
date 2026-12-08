package io.legado.app.core.host.lilacstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 丁香纹花序排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LilacstepHostTest {

    private fun host() = LilacstepHost()

    private fun inspect(h: LilacstepHost, racemeCount: Int, panelWidth: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(racemeCount = racemeCount, panelWidth = panelWidth, nowMs = nowMs))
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
    fun `three racemes width thirty ready with spacing ten`() {
        val h = host()
        inspect(h, 3, 30)
        assertTrue(h.state.resolved)
        assertEquals(3, h.state.racemeCount)
        assertEquals(30, h.state.panelWidth)
        assertEquals(10, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.reduceRacemes)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("lilacstep-ready", h.state.messageKey)
        assertEquals("lilacstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
        assertEquals(3, h.state.advisedCount)
    }

    @Test
    fun `four racemes width thirty leaves remainder two`() {
        val h = host()
        inspect(h, 4, 30)
        assertEquals(7, h.state.spacing)
        assertEquals(2, h.state.remainder)
        assertFalse(h.state.reduceRacemes)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `five racemes width thirty sits at spacing boundary and stays ready`() {
        val h = host()
        inspect(h, 5, 30)
        assertEquals(6, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.reduceRacemes)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `six racemes width thirty crowds and degrades`() {
        val h = host()
        inspect(h, 6, 30)
        assertEquals(5, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertTrue(h.state.reduceRacemes)
        assertEquals(StepReason.CROWDED, h.state.reason)
        assertEquals("lilacstep-reduce-racemes", h.state.messageKey)
        assertEquals("lilacstep-advice-cut-raceme", h.state.adviceKey)
        assertEquals(StepMark.CROWDED, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(5, h.state.advisedCount)
    }

    @Test
    fun `two racemes width twenty ready`() {
        val h = host()
        inspect(h, 2, 20)
        assertEquals(10, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `single raceme keeps full width as spacing`() {
        val h = host()
        inspect(h, 1, 10)
        assertEquals(10, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `raceme count zero fails`() {
        val h = host()
        inspect(h, 0, 30)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("lilacstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `width zero reports empty key`() {
        val h = host()
        inspect(h, 4, 0)
        assertEquals(StepReason.WIDTH_ZERO, h.state.reason)
        assertEquals("lilacstep-width-zero", h.state.messageKey)
        assertEquals("lilacstep-advice-set-width", h.state.adviceKey)
        assertEquals(StepMark.WIDTH_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(4, h.state.advisedCount)
    }

    @Test
    fun `negative raceme count fails`() {
        val h = host()
        inspect(h, -1, 30)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 4, -3)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `four racemes width twenty crowds`() {
        val h = host()
        inspect(h, 4, 20)
        assertEquals(5, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertTrue(h.state.reduceRacemes)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(3, h.state.advisedCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 3, 30)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 3, 30)
        inspect(h, 2, 20)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `crowded count accumulates`() {
        val h = host()
        inspect(h, 6, 30)
        inspect(h, 4, 20)
        assertEquals(2, h.stats.crowdedCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 3, 30)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["crowdedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
    }

    @Test
    fun `ready state keeps input echo`() {
        val h = host()
        inspect(h, 7, 56)
        assertTrue(h.state.resolved)
        assertEquals(7, h.state.racemeCount)
        assertEquals(56, h.state.panelWidth)
        assertEquals(8, h.state.spacing)
        assertEquals(StepStage.Ready, h.stage)
    }
}
