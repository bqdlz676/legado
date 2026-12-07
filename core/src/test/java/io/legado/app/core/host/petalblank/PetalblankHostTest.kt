package io.legado.app.core.host.petalblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 花边空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PetalblankHostTest {

    private fun host() = PetalblankHost()

    private fun inspect(h: PetalblankHost, total: Int, pitch: Int, petals: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(totalLength = total, pitch = pitch, petalCount = petals, nowMs = nowMs))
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
        inspect(h, 100, 20, 6)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("blank-ready", h.state.messageKey)
        assertEquals("blank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero length reports length zero key`() {
        val h = host()
        inspect(h, 0, 20, 6)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.LENGTH_ZERO, h.state.reason)
        assertEquals("blank-length-zero", h.state.messageKey)
        assertEquals("blank-advice-shorten-edge", h.state.adviceKey)
        assertEquals(BlankMark.LENGTH_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.lengthZeroCount)
    }

    @Test
    fun `zero pitch reports pitch invalid key`() {
        val h = host()
        inspect(h, 100, 0, 6)
        assertEquals(BlankReason.PITCH_INVALID, h.state.reason)
        assertEquals("blank-pitch-invalid", h.state.messageKey)
        assertEquals("blank-advice-set-pitch", h.state.adviceKey)
        assertEquals(BlankMark.PITCH_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.pitchInvalidCount)
    }

    @Test
    fun `zero petals reports petal zero key`() {
        val h = host()
        inspect(h, 100, 20, 0)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals("blank-petal-zero", h.state.messageKey)
        assertEquals("blank-advice-add-petals", h.state.adviceKey)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.petalZeroCount)
    }

    @Test
    fun `negative total length fails`() {
        val h = host()
        inspect(h, -1, 20, 6)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("blank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative pitch fails`() {
        val h = host()
        inspect(h, 100, -1, 6)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative petal count fails`() {
        val h = host()
        inspect(h, 100, 20, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `length zero wins over pitch and petal zero`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(BlankReason.LENGTH_ZERO, h.state.reason)
        assertEquals(BlankMark.LENGTH_ZERO, h.lastMark)
    }

    @Test
    fun `pitch invalid wins over petal zero`() {
        val h = host()
        inspect(h, 100, 0, 0)
        assertEquals(BlankReason.PITCH_INVALID, h.state.reason)
        assertEquals(BlankMark.PITCH_INVALID, h.lastMark)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 100, 20, 6)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 100, 20, 6)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["lengthZeroCount"])
        assertEquals(0, snap["pitchInvalidCount"])
        assertEquals(0, snap["petalZeroCount"])
    }

    @Test
    fun `empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 0, 20, 6)
        inspect(h, 100, 0, 6)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.lengthZeroCount)
        assertEquals(1, h.stats.pitchInvalidCount)
        assertEquals(0, h.stats.petalZeroCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 100, 20, 6)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(100, h.state.totalLength)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `ready resolution echoes original inputs`() {
        val h = host()
        inspect(h, 120, 15, 8)
        assertEquals(120, h.state.totalLength)
        assertEquals(15, h.state.pitch)
        assertEquals(8, h.state.petalCount)
    }

    @Test
    fun `event total counts every dispatched event`() {
        val h = host()
        inspect(h, 100, 20, 6)
        inspect(h, 0, 20, 6)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
