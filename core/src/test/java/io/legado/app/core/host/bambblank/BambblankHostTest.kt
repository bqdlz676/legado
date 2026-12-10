package io.legado.app.core.host.bambblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竹节纹空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BambblankHostTest {

    private fun host() = BambblankHost()

    private fun inspect(h: BambblankHost, total: Int, pitch: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(totalHeight = total, pitch = pitch, nodeDiameter = diameter, nowMs = nowMs))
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
        assertEquals("bambblank-ready", h.state.messageKey)
        assertEquals("bambblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero height reports height zero key`() {
        val h = host()
        inspect(h, 0, 20, 6)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.HEIGHT_ZERO, h.state.reason)
        assertEquals("bambblank-height-zero", h.state.messageKey)
        assertEquals("bambblank-advice-set-height", h.state.adviceKey)
        assertEquals(BlankMark.HEIGHT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.heightZeroCount)
    }

    @Test
    fun `zero pitch reports pitch invalid key`() {
        val h = host()
        inspect(h, 100, 0, 6)
        assertEquals(BlankReason.PITCH_INVALID, h.state.reason)
        assertEquals("bambblank-pitch-invalid", h.state.messageKey)
        assertEquals("bambblank-advice-set-pitch", h.state.adviceKey)
        assertEquals(BlankMark.PITCH_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.pitchInvalidCount)
    }

    @Test
    fun `zero diameter reports diameter zero key`() {
        val h = host()
        inspect(h, 100, 20, 0)
        assertEquals(BlankReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("bambblank-diameter-zero", h.state.messageKey)
        assertEquals("bambblank-advice-add-diameter", h.state.adviceKey)
        assertEquals(BlankMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.diameterZeroCount)
    }

    @Test
    fun `negative total height fails`() {
        val h = host()
        inspect(h, -1, 20, 6)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("bambblank-invalid-input", h.lastHint)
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
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 100, 20, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `height zero wins over pitch and diameter zero`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(BlankReason.HEIGHT_ZERO, h.state.reason)
        assertEquals(BlankMark.HEIGHT_ZERO, h.lastMark)
    }

    @Test
    fun `pitch invalid wins over diameter zero`() {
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
        assertEquals(0, snap["heightZeroCount"])
        assertEquals(0, snap["pitchInvalidCount"])
        assertEquals(0, snap["diameterZeroCount"])
    }

    @Test
    fun `empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 0, 20, 6)
        inspect(h, 100, 0, 6)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.heightZeroCount)
        assertEquals(1, h.stats.pitchInvalidCount)
        assertEquals(0, h.stats.diameterZeroCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 100, 20, 6)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(100, h.state.totalHeight)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `ready resolution echoes original inputs`() {
        val h = host()
        inspect(h, 120, 15, 8)
        assertEquals(120, h.state.totalHeight)
        assertEquals(15, h.state.pitch)
        assertEquals(8, h.state.nodeDiameter)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 100, 20, 6)
        inspect(h, 0, 20, 6)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `snapshot keys tally empty invalid and per zero kind`() {
        val h = host()
        inspect(h, 0, 20, 6)
        inspect(h, 100, 0, 6)
        inspect(h, 100, 20, 6)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(2, snap["emptyCount"])
        assertEquals(1, snap["heightZeroCount"])
        assertEquals(1, snap["pitchInvalidCount"])
        assertEquals(0, snap["diameterZeroCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, h.reasonCode)
    }
}
