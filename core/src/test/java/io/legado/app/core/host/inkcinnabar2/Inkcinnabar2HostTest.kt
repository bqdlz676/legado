package io.legado.app.core.host.inkcinnabar2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse

/**
 * 朱砂墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 判据编号与 Model KDoc / Host 迁移要点一一对应。
 */
class Inkcinnabar2HostTest {

    private fun host(mercury: Float = 0.6f, oil: Float = 0.5f): Inkcinnabar2Host =
        Inkcinnabar2Host(CinnabarSpec(mercuryRatio = mercury, oilRatio = oil))

    @Test
    fun `judge6 fresh host starts raw with baseline spec`() {
        val h = host()
        assertEquals(CinnabarStage.Raw, h.stage)
        assertEquals(0.6f, h.state.spec.mercuryRatio, 1e-6f)
        assertEquals(0.5f, h.state.spec.oilRatio, 1e-6f)
        assertFalse(h.state.sealed)
    }

    @Test
    fun `judge1 mercury below zero clamps to zero and counts clamped`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetMercury(-0.2f))
        assertEquals(0f, h.state.spec.mercuryRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(CinnabarMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `judge1 mercury above one clamps to one`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetMercury(1.8f))
        assertEquals(1f, h.state.spec.mercuryRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `judge1 inclusive bounds zero and one are not clamped`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetMercury(0f))
        assertEquals(0, h.stats.clampedCount)
        h.dispatch(CinnabarEvent.SetMercury(1f))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `judge2 oil below zero and above one clamp`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetOil(-0.1f))
        assertEquals(0f, h.state.spec.oilRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(CinnabarEvent.SetOil(1.4f))
        assertEquals(1f, h.state.spec.oilRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `judge2 inclusive bounds zero and one are not clamped`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetOil(0f))
        assertEquals(0, h.stats.clampedCount)
        h.dispatch(CinnabarEvent.SetOil(1f))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `judge3 vermilion follows mercury weight plus oil weight`() {
        val h = host(mercury = 0.6f, oil = 0.5f)
        // 0.6×0.75 + 0.5×0.2 = 0.45 + 0.10 = 0.55
        assertEquals(0.55f, h.state.vermilion, 1e-6f)
    }

    @Test
    fun `judge3 vermilion never exceeds one at maximum inputs`() {
        val h = host(mercury = 1f, oil = 1f)
        // 1×0.75 + 1×0.2 = 0.95，min(1, …) 不越顶
        assertTrue(h.state.vermilion <= 1f)
        assertEquals(0.95f, h.state.vermilion, 1e-6f)
    }

    @Test
    fun `judge4 seal with high vermilion lands sealed`() {
        val h = host(mercury = 1f, oil = 1f)
        h.dispatch(CinnabarEvent.Seal)
        assertEquals(CinnabarStage.Sealed, h.stage)
        assertTrue(h.state.sealed)
        assertEquals(CinnabarMark.SEALED, h.lastMark)
        assertEquals(1, h.stats.sealedCount)
    }

    @Test
    fun `judge4 seal with low vermilion lands ground`() {
        val h = host(mercury = 0.2f, oil = 0.2f)
        h.dispatch(CinnabarEvent.Seal)
        assertEquals(CinnabarStage.Ground, h.stage)
        assertFalse(h.state.sealed)
        assertEquals(CinnabarMark.GROUND, h.lastMark)
    }

    @Test
    fun `judge4 seal gate is strict greater than two sided`() {
        val below = host(mercury = 0.3f, oil = 0.2f)
        below.dispatch(CinnabarEvent.Seal)
        assertEquals(CinnabarStage.Ground, below.stage)
        val above = host(mercury = 0.8f, oil = 0.5f)
        above.dispatch(CinnabarEvent.Seal)
        assertEquals(CinnabarStage.Sealed, above.stage)
    }

    @Test
    fun `judge5 same mercury repeated leaves vermilion unchanged and marks idempotent`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetMercury(0.6f))
        val vermilionAfterFirst = h.state.vermilion
        h.dispatch(CinnabarEvent.SetMercury(0.6f))
        assertEquals(vermilionAfterFirst, h.state.vermilion, 1e-6f)
        assertEquals(CinnabarMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `judge6 reset returns to baseline and lands reset`() {
        val h = host(mercury = 1f, oil = 1f)
        h.dispatch(CinnabarEvent.Seal)
        h.dispatch(CinnabarEvent.Reset)
        assertEquals(CinnabarStage.Reset, h.stage)
        assertEquals(1f, h.state.spec.mercuryRatio, 1e-6f)
        assertEquals(1f, h.state.spec.oilRatio, 1e-6f)
        assertFalse(h.state.sealed)
    }

    @Test
    fun `boundary non finite mercury is rejected and state untouched`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetMercury(Float.NaN))
        assertEquals(CinnabarMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CinnabarStage.Raw, h.stage)
        h.dispatch(CinnabarEvent.SetOil(Float.POSITIVE_INFINITY))
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `failed reason names mercury field`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetMercury(Float.NaN))
        assertTrue(h.reason!!.contains("汞料"))
    }

    @Test
    fun `reset after invalid clears reason and mark`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetOil(Float.POSITIVE_INFINITY))
        h.dispatch(CinnabarEvent.Reset)
        assertEquals(CinnabarStage.Reset, h.stage)
        assertEquals(null, h.reason)
        assertEquals(CinnabarMark.PLAIN, h.lastMark)
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetMercury(0.8f))
        h.dispatch(CinnabarEvent.Seal)
        h.dispatch(CinnabarEvent.Reset)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `stats snapshot exposes counters and merge adds fields associatively`() {
        val h = host()
        h.dispatch(CinnabarEvent.SetMercury(0.8f))
        h.dispatch(CinnabarEvent.SetOil(0.7f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        val merged = Inkcinnabar2Stats.Empty.merge(h.stats).merge(h.stats)
        assertEquals(h.stats.eventTotal * 2, merged.eventTotal)
        assertEquals(h.stats.successCount * 2, merged.successCount)
        assertTrue(Inkcinnabar2Stats.Empty.snapshot().values.all { it == 0 })
    }
}
