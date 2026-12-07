package io.legado.app.core.host.pomeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石榴纹空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PomeblankHostTest {

    private fun host() = PomeblankHost()

    private fun inspect(h: PomeblankHost, diameter: Int, seeds: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(fruitDiameter = diameter, seedCount = seeds, width = width, nowMs = nowMs))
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
        inspect(h, 20, 16, 100)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("pomeblank-ready", h.state.messageKey)
        assertEquals("pomeblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero diameter reports diameter zero key`() {
        val h = host()
        inspect(h, 0, 16, 100)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("pomeblank-diameter-zero", h.state.messageKey)
        assertEquals("pomeblank-advice-set-diameter", h.state.adviceKey)
        assertEquals(BlankMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.diameterZeroCount)
    }

    @Test
    fun `zero seed count reports seed zero key`() {
        val h = host()
        inspect(h, 20, 0, 100)
        assertEquals(BlankReason.SEED_ZERO, h.state.reason)
        assertEquals("pomeblank-seed-zero", h.state.messageKey)
        assertEquals("pomeblank-advice-add-seed", h.state.adviceKey)
        assertEquals(BlankMark.SEED_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.seedZeroCount)
    }

    @Test
    fun `zero width reports width invalid key`() {
        val h = host()
        inspect(h, 20, 16, 0)
        assertEquals(BlankReason.WIDTH_INVALID, h.state.reason)
        assertEquals("pomeblank-width-invalid", h.state.messageKey)
        assertEquals("pomeblank-advice-set-width", h.state.adviceKey)
        assertEquals(BlankMark.WIDTH_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.widthInvalidCount)
    }

    @Test
    fun `diameter zero wins over seed and width zero`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(BlankReason.DIAMETER_ZERO, h.state.reason)
        assertEquals(BlankMark.DIAMETER_ZERO, h.lastMark)
    }

    @Test
    fun `seed zero wins over width invalid`() {
        val h = host()
        inspect(h, 20, 0, 0)
        assertEquals(BlankReason.SEED_ZERO, h.state.reason)
        assertEquals(BlankMark.SEED_ZERO, h.lastMark)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, -1, 16, 100)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("pomeblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative seed count fails`() {
        val h = host()
        inspect(h, 20, -1, 100)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 20, 16, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 20, 16, 100)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `diameter zero counter accumulates`() {
        val h = host()
        inspect(h, 0, 16, 100)
        inspect(h, 0, 0, 100)
        assertEquals(2, h.stats.diameterZeroCount)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `seed zero counter accumulates`() {
        val h = host()
        inspect(h, 20, 0, 100)
        inspect(h, 20, 0, 0)
        assertEquals(2, h.stats.seedZeroCount)
        assertEquals(0, h.stats.widthInvalidCount)
    }

    @Test
    fun `width invalid counter accumulates`() {
        val h = host()
        inspect(h, 20, 16, 0)
        inspect(h, 20, 16, 0)
        assertEquals(2, h.stats.widthInvalidCount)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 20, 16, 100)
        inspect(h, -3, -2, -1)
        assertTrue(h.state.resolved)
        assertEquals(20, h.state.fruitDiameter)
        assertEquals(16, h.state.seedCount)
        assertEquals(100, h.state.width)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 20, 16, 100)
        inspect(h, 0, 16, 100)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `stats snapshot on ready carries stable keys`() {
        val h = host()
        inspect(h, 20, 16, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["diameterZeroCount"])
        assertEquals(0, snap["seedZeroCount"])
        assertEquals(0, snap["widthInvalidCount"])
    }
}
