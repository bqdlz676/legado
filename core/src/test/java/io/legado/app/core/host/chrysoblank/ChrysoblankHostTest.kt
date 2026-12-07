package io.legado.app.core.host.chrysoblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菊瓣纹空态收口纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChrysoblankHostTest {

    private fun host() = ChrysoblankHost()

    private fun inspect(h: ChrysoblankHost, count: Int, diameter: Int, rings: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(petalCount = count, flowerDiameter = diameter, ringCount = rings, nowMs = nowMs))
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
    fun `all positive resolves ready`() {
        val h = host()
        inspect(h, 12, 60, 2)
        assertTrue(h.state.resolved)
        assertFalse(h.state.blank)
        assertEquals(0, h.state.blankOrdinal)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("chrysoblank-ready", h.state.messageKey)
        assertEquals("chrysoblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `petal zero reports blank ordinal one`() {
        val h = host()
        inspect(h, 0, 60, 2)
        assertFalse(h.state.resolved)
        assertTrue(h.state.blank)
        assertEquals(1, h.state.blankOrdinal)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals("chrysoblank-petal-zero", h.state.messageKey)
        assertEquals("chrysoblank-advice-set-count", h.state.adviceKey)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `diameter invalid reports blank ordinal two`() {
        val h = host()
        inspect(h, 12, 0, 2)
        assertFalse(h.state.resolved)
        assertTrue(h.state.blank)
        assertEquals(2, h.state.blankOrdinal)
        assertEquals(BlankReason.DIAMETER_INVALID, h.state.reason)
        assertEquals("chrysoblank-diameter-invalid", h.state.messageKey)
        assertEquals("chrysoblank-advice-set-diameter", h.state.adviceKey)
        assertEquals(BlankMark.DIAMETER_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `ring zero reports blank ordinal three`() {
        val h = host()
        inspect(h, 12, 60, 0)
        assertFalse(h.state.resolved)
        assertTrue(h.state.blank)
        assertEquals(3, h.state.blankOrdinal)
        assertEquals(BlankReason.RING_ZERO, h.state.reason)
        assertEquals("chrysoblank-ring-zero", h.state.messageKey)
        assertEquals("chrysoblank-advice-set-ring", h.state.adviceKey)
        assertEquals(BlankMark.RING_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative petal fails with invalid code`() {
        val h = host()
        inspect(h, -1, 60, 2)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("chrysoblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 12, -1, 2)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative ring fails`() {
        val h = host()
        inspect(h, 12, 60, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `petal zero wins over other zeros`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals(1, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `diameter invalid wins over ring zero`() {
        val h = host()
        inspect(h, 12, 0, 0)
        assertEquals(BlankReason.DIAMETER_INVALID, h.state.reason)
        assertEquals(2, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 12, 60, 2)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 12, 60, 2)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["petalZeroCount"])
        assertEquals(0, snap["diameterInvalidCount"])
        assertEquals(0, snap["ringZeroCount"])
    }

    @Test
    fun `three blank types accumulate separately`() {
        val h = host()
        inspect(h, 0, 60, 2)
        inspect(h, 12, 0, 2)
        inspect(h, 12, 60, 0)
        assertEquals(3, h.stats.emptyCount)
        assertEquals(1, h.stats.petalZeroCount)
        assertEquals(1, h.stats.diameterInvalidCount)
        assertEquals(1, h.stats.ringZeroCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 12, 60, 2)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(12, h.state.petalCount)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 12, 60, 2)
        inspect(h, 0, 60, 2)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `blank resolution echoes original inputs`() {
        val h = host()
        inspect(h, 12, 60, 2)
        assertEquals(12, h.state.petalCount)
        assertEquals(60, h.state.flowerDiameter)
        assertEquals(2, h.state.ringCount)
        assertEquals(BlankStage.Ready, h.stage)
    }
}
