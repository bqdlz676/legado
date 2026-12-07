package io.legado.app.core.host.ruyistep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 如意云头高宽配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RuyistepHostTest {

    private fun host() = RuyistepHost()

    private fun inspect(h: RuyistepHost, headHeight: Int, headWidth: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(headHeight = headHeight, headWidth = headWidth, nowMs = nowMs))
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
    fun `tall head resolves ready with full suggested count`() {
        val h = host()
        inspect(h, 120, 120)
        assertTrue(h.state.resolved)
        assertEquals(1000, h.state.ratioPerMille)
        assertFalse(h.state.flat)
        assertEquals(5, h.state.suggestCount)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("ruyistep-ready", h.state.messageKey)
        assertEquals("ruyistep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `ratio at six hundred boundary stays ready`() {
        val h = host()
        inspect(h, 72, 120)
        assertEquals(600, h.state.ratioPerMille)
        assertFalse(h.state.flat)
        assertEquals(5, h.state.suggestCount)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `ratio just under six hundred degrades and halves count`() {
        val h = host()
        inspect(h, 71, 120)
        assertFalse(h.state.resolved)
        assertEquals(591, h.state.ratioPerMille)
        assertTrue(h.state.flat)
        assertEquals(2, h.state.suggestCount)
        assertEquals(StepReason.TOO_FLAT, h.state.reason)
        assertEquals("ruyistep-too-flat", h.state.messageKey)
        assertEquals("ruyistep-advice-raise-head", h.state.adviceKey)
        assertEquals(StepMark.TOO_FLAT, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `short wide head halves suggested count`() {
        val h = host()
        inspect(h, 60, 120)
        assertEquals(500, h.state.ratioPerMille)
        assertTrue(h.state.flat)
        assertEquals(2, h.state.suggestCount)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `square head keeps one suggested count`() {
        val h = host()
        inspect(h, 24, 24)
        assertEquals(1000, h.state.ratioPerMille)
        assertFalse(h.state.flat)
        assertEquals(1, h.state.suggestCount)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `flat single unit count stays one after halving`() {
        val h = host()
        inspect(h, 10, 24)
        assertEquals(416, h.state.ratioPerMille)
        assertTrue(h.state.flat)
        assertEquals(1, h.state.suggestCount)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `zero height reports empty key`() {
        val h = host()
        inspect(h, 0, 120)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.HEIGHT_ZERO, h.state.reason)
        assertEquals("ruyistep-height-zero", h.state.messageKey)
        assertEquals("ruyistep-advice-set-height", h.state.adviceKey)
        assertEquals(0, h.state.ratioPerMille)
        assertEquals(0, h.state.suggestCount)
        assertEquals(StepMark.HEIGHT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `zero width fails with invalid code`() {
        val h = host()
        inspect(h, 120, 0)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("ruyistep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative height fails`() {
        val h = host()
        inspect(h, -1, 120)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 120, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 120, 120)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 120, 120)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["flatCount"])
    }

    @Test
    fun `degraded and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 60, 120)
        inspect(h, 0, 120)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.flatCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 120, 120)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(120, h.state.headHeight)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 120, 120)
        inspect(h, 0, 120)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `ready resolution echoes inputs with exact per mille`() {
        val h = host()
        inspect(h, 150, 100)
        assertEquals(150, h.state.headHeight)
        assertEquals(100, h.state.headWidth)
        assertEquals(1500, h.state.ratioPerMille)
        assertEquals(4, h.state.suggestCount)
        assertFalse(h.state.flat)
    }
}
