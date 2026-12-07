package io.legado.app.core.host.bambstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竹节纹节径配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BambstepHostTest {

    private fun host() = BambstepHost()

    private fun inspect(h: BambstepHost, pitch: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(pitch = pitch, nodeDiameter = diameter, nowMs = nowMs))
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
    fun `normal ratio resolves ready`() {
        val h = host()
        inspect(h, 40, 16)
        assertTrue(h.state.resolved)
        assertEquals(40, h.state.segmentLength)
        assertEquals(400, h.state.ratioPerMille)
        assertFalse(h.state.thin)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("bambstep-ready", h.state.messageKey)
        assertEquals("bambstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `thin ratio degrades`() {
        val h = host()
        inspect(h, 40, 10)
        assertFalse(h.state.resolved)
        assertEquals(250, h.state.ratioPerMille)
        assertTrue(h.state.thin)
        assertEquals(StepReason.TOO_THIN, h.state.reason)
        assertEquals("bambstep-too-thin", h.state.messageKey)
        assertEquals("bambstep-advice-thicken", h.state.adviceKey)
        assertEquals(StepMark.TOO_THIN, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `ratio exactly three hundred is not thin`() {
        val h = host()
        inspect(h, 40, 12)
        assertEquals(300, h.state.ratioPerMille)
        assertFalse(h.state.thin)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `ratio just under three hundred is thin`() {
        val h = host()
        inspect(h, 40, 11)
        assertEquals(275, h.state.ratioPerMille)
        assertTrue(h.state.thin)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `zero diameter reports empty key`() {
        val h = host()
        inspect(h, 40, 0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("bambstep-diameter-zero", h.state.messageKey)
        assertEquals("bambstep-advice-set-diameter", h.state.adviceKey)
        assertEquals(0, h.state.ratioPerMille)
        assertEquals(StepMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `zero pitch fails with invalid code`() {
        val h = host()
        inspect(h, 0, 10)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("bambstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative pitch fails`() {
        val h = host()
        inspect(h, -1, 10)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 40, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 40, 16)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 40, 16)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["thinCount"])
    }

    @Test
    fun `thin and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 40, 10)
        inspect(h, 40, 0)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.thinCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 40, 16)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(40, h.state.pitch)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `segment length echoes pitch and ratio at boundary`() {
        val h = host()
        inspect(h, 60, 18)
        assertEquals(60, h.state.segmentLength)
        assertEquals(300, h.state.ratioPerMille)
        assertFalse(h.state.thin)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `ratio integer division truncates toward zero`() {
        val h = host()
        inspect(h, 30, 4)
        assertEquals(133, h.state.ratioPerMille)
        assertTrue(h.state.thin)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 40, 16)
        inspect(h, 40, 10)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
