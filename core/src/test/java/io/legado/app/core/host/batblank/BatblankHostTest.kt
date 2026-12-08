package io.legado.app.core.host.batblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蝠纹空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BatblankHostTest {

    private fun host() = BatblankHost()

    private fun inspect(h: BatblankHost, span: Int, folds: Int, pitch: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(wingspan = span, foldCount = folds, pitch = pitch, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `valid inputs resolve ready with ready keys`() {
        val h = host()
        inspect(h, 100, 4, 20)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("batblank-ready", h.state.messageKey)
        assertEquals("batblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero span reports span zero key`() {
        val h = host()
        inspect(h, 0, 4, 20)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.SPAN_ZERO, h.state.reason)
        assertEquals("batblank-span-zero", h.state.messageKey)
        assertEquals("batblank-advice-set-span", h.state.adviceKey)
        assertEquals(BlankMark.SPAN_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.spanZeroCount)
    }

    @Test
    fun `zero folds reports fold invalid key`() {
        val h = host()
        inspect(h, 100, 0, 20)
        assertEquals(BlankReason.FOLD_INVALID, h.state.reason)
        assertEquals("batblank-fold-invalid", h.state.messageKey)
        assertEquals("batblank-advice-set-folds", h.state.adviceKey)
        assertEquals(BlankMark.FOLD_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.foldInvalidCount)
    }

    @Test
    fun `zero pitch reports pitch zero key`() {
        val h = host()
        inspect(h, 100, 4, 0)
        assertEquals(BlankReason.PITCH_ZERO, h.state.reason)
        assertEquals("batblank-pitch-zero", h.state.messageKey)
        assertEquals("batblank-advice-set-pitch", h.state.adviceKey)
        assertEquals(BlankMark.PITCH_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.pitchZeroCount)
    }

    @Test
    fun `negative wingspan fails`() {
        val h = host()
        inspect(h, -1, 4, 20)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("batblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative folds fails`() {
        val h = host()
        inspect(h, 100, -1, 20)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative pitch fails`() {
        val h = host()
        inspect(h, 100, 4, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `span zero wins over folds and pitch zero`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(BlankReason.SPAN_ZERO, h.state.reason)
        assertEquals(BlankMark.SPAN_ZERO, h.lastMark)
    }

    @Test
    fun `fold invalid wins over pitch zero`() {
        val h = host()
        inspect(h, 100, 0, 0)
        assertEquals(BlankReason.FOLD_INVALID, h.state.reason)
        assertEquals(BlankMark.FOLD_INVALID, h.lastMark)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 100, 4, 20)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 100, 4, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["spanZeroCount"])
        assertEquals(0, snap["foldInvalidCount"])
        assertEquals(0, snap["pitchZeroCount"])
    }

    @Test
    fun `empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 0, 4, 20)
        inspect(h, 100, 0, 20)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.spanZeroCount)
        assertEquals(1, h.stats.foldInvalidCount)
        assertEquals(0, h.stats.pitchZeroCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 100, 4, 20)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(100, h.state.wingspan)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `ready resolution echoes original inputs`() {
        val h = host()
        inspect(h, 120, 6, 15)
        assertEquals(120, h.state.wingspan)
        assertEquals(6, h.state.foldCount)
        assertEquals(15, h.state.pitch)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 100, 4, 20)
        inspect(h, 0, 4, 20)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
