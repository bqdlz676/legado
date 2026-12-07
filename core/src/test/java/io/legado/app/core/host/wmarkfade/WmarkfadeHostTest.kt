package io.legado.app.core.host.wmarkfade

import io.legado.app.core.host.wmarkfade.WmarkfadeEvent
import io.legado.app.core.host.wmarkfade.WmarkfadeHost
import io.legado.app.core.host.wmarkfade.WmarkfadeMark
import io.legado.app.core.host.wmarkfade.WmarkfadeStage
import io.legado.app.core.host.wmarkfade.WmarkfadeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 透明度衰减单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 不透明度按 alpha × (1000 − ratio) / 1000 整数口径钉死，可读下限 120。
 */
class WmarkfadeHostTest {

    private fun host() = WmarkfadeHost()

    @Test
    fun `fresh host starts empty with zero opacity`() {
        val h = host()
        assertEquals(WmarkfadeStage.Empty, h.stage)
        assertEquals(0, h.state.opacity)
        assertFalse(h.state.belowFloor)
    }

    @Test
    fun `full alpha at center keeps full opacity`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(1000, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(0, 1L))
        assertEquals(1000, h.state.opacity)
        assertFalse(h.state.belowFloor)
        assertEquals(WmarkfadeStage.Ready, h.stage)
    }

    @Test
    fun `half alpha at center keeps half opacity`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(500, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(0, 1L))
        assertEquals(500, h.state.opacity)
    }

    @Test
    fun `full alpha at half ratio halves opacity`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(1000, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(500, 1L))
        assertEquals(500, h.state.opacity)
    }

    @Test
    fun `ratio at edge drops opacity to zero and flags low read`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(1000, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(1000, 1L))
        assertEquals(0, h.state.opacity)
        assertTrue(h.state.belowFloor)
        assertEquals(WmarkfadeStage.Degraded, h.stage)
        assertEquals(WmarkfadeMark.LOW_READ, h.lastMark)
        assertEquals(1, h.stats.lowReadCount)
    }

    @Test
    fun `opacity exactly one twenty stays above floor`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(120, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(0, 1L))
        assertEquals(120, h.state.opacity)
        assertFalse(h.state.belowFloor)
    }

    @Test
    fun `opacity one nineteen falls below floor`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(119, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(0, 1L))
        assertEquals(119, h.state.opacity)
        assertTrue(h.state.belowFloor)
    }

    @Test
    fun `alpha above thousand clamps to thousand and counts clamped`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetRatio(0, 1L))
        h.dispatch(WmarkfadeEvent.SetAlpha(1500, 1L))
        assertEquals(1000, h.state.spec.alpha)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(WmarkfadeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `ratio above thousand clamps to thousand`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(1000, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(1500, 1L))
        assertEquals(1000, h.state.spec.ratio)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative alpha fails with reason`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(-1, 1L))
        assertEquals(WmarkfadeStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative ratio fails`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetRatio(-9, 1L))
        assertEquals(WmarkfadeStage.Failed, h.stage)
        assertEquals(WmarkfadeMark.INVALID, h.lastMark)
    }

    @Test
    fun `repeating same alpha is idempotent`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(500, 1L))
        h.dispatch(WmarkfadeEvent.SetAlpha(500, 2L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(WmarkfadeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `failed stage rejects later events`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(-1, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(0, 1L))
        assertEquals(WmarkfadeStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(500, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(250, 1L))
        h.dispatch(WmarkfadeEvent.Reset)
        assertEquals(WmarkfadeStage.Empty, h.stage)
        assertEquals(0, h.state.opacity)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `zero alpha at center is below floor`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(0, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(0, 1L))
        assertEquals(0, h.state.opacity)
        assertTrue(h.state.belowFloor)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(WmarkfadeEvent.SetAlpha(119, 1L))
        h.dispatch(WmarkfadeEvent.SetRatio(0, 1L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["lowReadCount"])
        val emptySnap = WmarkfadeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
