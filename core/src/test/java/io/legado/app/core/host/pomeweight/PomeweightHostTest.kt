package io.legado.app.core.host.pomeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石榴纹压深配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PomeweightHostTest {

    private fun host() = PomeweightHost()

    private fun inspect(h: PomeweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Inspect(pressDepth = depth, paperThickness = thickness, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `safe depth resolves ready with ready keys`() {
        val h = host()
        inspect(h, 4, 10)
        assertTrue(h.state.resolved)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("pomeweight-ready", h.state.messageKey)
        assertEquals("pomeweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `shallow depth relief is thickness minus depth`() {
        val h = host()
        inspect(h, 4, 10)
        assertEquals(6, h.state.reliefHeight)
        assertFalse(h.state.pierce)
    }

    @Test
    fun `pierce above three fifths`() {
        val h = host()
        inspect(h, 7, 10)
        assertTrue(h.state.pierce)
        assertEquals(3, h.state.reliefHeight)
        assertEquals(WeightReason.PIERCE, h.state.reason)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals("pomeweight-pierce", h.state.messageKey)
        assertEquals("pomeweight-advice-lift-depth", h.state.adviceKey)
        assertEquals(1, h.stats.pierceCount)
    }

    @Test
    fun `boundary equal three fifths is not pierce`() {
        val h = host()
        inspect(h, 6, 10)
        assertFalse(h.state.pierce)
        assertEquals(4, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `relief zero when depth meets thickness`() {
        val h = host()
        inspect(h, 10, 10)
        assertEquals(0, h.state.reliefHeight)
        assertTrue(h.state.pierce)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `advised depth is integer quotient of three fifths`() {
        val h = host()
        inspect(h, 4, 10)
        assertEquals(6, h.state.advisedDepth)
    }

    @Test
    fun `advised depth rounds down for odd thickness`() {
        val h = host()
        inspect(h, 2, 8)
        assertEquals(4, h.state.advisedDepth)
        assertEquals(6, h.state.reliefHeight)
    }

    @Test
    fun `zero press depth reports no press empty`() {
        val h = host()
        inspect(h, 0, 10)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.NO_PRESS, h.state.reason)
        assertEquals("pomeweight-no-press", h.state.messageKey)
        assertEquals("pomeweight-advice-set-depth", h.state.adviceKey)
        assertEquals(WeightMark.NO_PRESS, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(10, h.state.reliefHeight)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("pomeweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 4, -10)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero thickness fails division guard`() {
        val h = host()
        inspect(h, 4, 0)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 4, 10)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats accumulate across inspects`() {
        val h = host()
        inspect(h, 7, 10)
        inspect(h, 0, 10)
        inspect(h, 4, 10)
        assertEquals(1, h.stats.pierceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 4, 10)
        inspect(h, -3, 0)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.pressDepth)
        assertEquals(10, h.state.paperThickness)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 4, 10)
        inspect(h, 0, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `stats snapshot on ready carries stable keys`() {
        val h = host()
        inspect(h, 4, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["pierceCount"])
    }
}
