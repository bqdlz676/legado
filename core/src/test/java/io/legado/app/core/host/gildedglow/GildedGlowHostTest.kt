package io.legado.app.core.host.gildedglow

import io.legado.app.core.host.gildedglow.GildedGlowEvent
import io.legado.app.core.host.gildedglow.GildedGlowHost
import io.legado.app.core.host.gildedglow.GildedGlowStats
import io.legado.app.core.host.gildedglow.GlowMark
import io.legado.app.core.host.gildedglow.GlowSpec
import io.legado.app.core.host.gildedglow.GlowStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 暖金辉光状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GildedGlowHostTest {

    private fun triggered(atMs: Long = 0L): GildedGlowHost {
        val h = GildedGlowHost()
        h.dispatch(GildedGlowEvent.Trigger(atMs))
        return h
    }

    @Test
    fun `fresh host starts empty with zero active ms`() {
        val h = GildedGlowHost()
        assertEquals(GlowStage.Empty, h.stage)
        assertEquals(0L, h.state.activeMs)
        assertEquals("OUTER", h.state.mode)
    }

    @Test
    fun `spec clamps intensity radius and hue both sides`() {
        val h = GildedGlowHost()
        h.dispatch(GildedGlowEvent.SetSpec(GlowSpec(intensity = 1.7f, radiusDp = 60f, hueShift = 40f)))
        assertEquals(1f, h.state.spec.intensity, 1e-4f)
        assertEquals(48f, h.state.spec.radiusDp, 1e-4f)
        assertEquals(30f, h.state.spec.hueShift, 1e-4f)
        assertEquals(3, h.stats.clampedCount)

        h.dispatch(GildedGlowEvent.SetSpec(GlowSpec(intensity = -0.4f, radiusDp = -5f, hueShift = -40f)))
        assertEquals(0f, h.state.spec.intensity, 1e-4f)
        assertEquals(0f, h.state.spec.radiusDp, 1e-4f)
        assertEquals(-30f, h.state.spec.hueShift, 1e-4f)
    }

    @Test
    fun `trigger records timestamp and resets active ms`() {
        val h = triggered(1000L)
        assertEquals(GlowStage.Ready, h.stage)
        assertEquals(0L, h.state.activeMs)
    }

    @Test
    fun `none mode trigger is ignored without state change`() {
        val h = GildedGlowHost()
        h.dispatch(GildedGlowEvent.SetMode("NONE"))
        h.dispatch(GildedGlowEvent.Trigger(50L))
        assertEquals(GlowStage.Empty, h.stage)
        assertEquals(0L, h.state.activeMs)
        assertEquals(1, h.stats.ignoredCount)
        assertEquals(GlowMark.IGNORED, h.lastMark)
    }

    @Test
    fun `later trigger replaces timestamp while equal or earlier is debounced`() {
        val h = triggered(1000L)
        h.dispatch(GildedGlowEvent.Trigger(1200L))
        assertEquals(0L, h.state.activeMs)
        h.dispatch(GildedGlowEvent.Trigger(1100L))
        assertEquals(1, h.stats.debouncedCount)
        assertEquals(GlowMark.DEBOUNCED, h.lastMark)
    }

    @Test
    fun `partial decay advances active ms linearly`() {
        val h = triggered(0L)
        h.dispatch(GildedGlowEvent.Decay(200L))
        assertEquals(200L, h.state.activeMs)
    }

    @Test
    fun `decay past fade duration clears timestamp and counts faded`() {
        val h = triggered(0L)
        h.dispatch(GildedGlowEvent.Decay(700L))
        assertEquals(0L, h.state.activeMs)
        assertEquals(1, h.stats.fadedCount)
        assertEquals(GlowMark.FADED, h.lastMark)
    }

    @Test
    fun `clock backward does not raise intensity and counts monotonic`() {
        val h = triggered(0L)
        h.dispatch(GildedGlowEvent.Decay(300L))
        assertEquals(300L, h.state.activeMs)
        h.dispatch(GildedGlowEvent.Decay(100L))
        assertEquals(300L, h.state.activeMs)
        assertEquals(1, h.stats.monotonicCount)
    }

    @Test
    fun `unknown mode name keeps original mode and counts invalid`() {
        val h = GildedGlowHost()
        h.dispatch(GildedGlowEvent.SetMode("SIDEWAYS"))
        assertEquals("OUTER", h.state.mode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = triggered(42L)
        h.dispatch(GildedGlowEvent.Decay(120L))
        h.dispatch(GildedGlowEvent.Reset)
        assertEquals(GlowStage.Empty, h.stage)
        assertEquals(0L, h.state.activeMs)
        assertEquals("OUTER", h.state.mode)
    }

    @Test
    fun `non finite spec enters failed with reason`() {
        val h = GildedGlowHost()
        h.dispatch(GildedGlowEvent.SetSpec(GlowSpec(intensity = Float.NaN, radiusDp = 24f, hueShift = 0f)))
        assertEquals(GlowStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = triggered(0L)
        h.dispatch(GildedGlowEvent.Decay(700L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["fadedCount"])
        val emptySnap = GildedGlowStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `inner mode accepts trigger`() {
        val h = GildedGlowHost()
        h.dispatch(GildedGlowEvent.SetMode("INNER"))
        h.dispatch(GildedGlowEvent.Trigger(80L))
        assertEquals("INNER", h.state.mode)
        assertEquals(GlowStage.Ready, h.stage)
    }

    @Test
    fun `clamped spec after trigger lands degraded`() {
        val h = triggered(0L)
        h.dispatch(GildedGlowEvent.SetSpec(GlowSpec(intensity = 2f, radiusDp = 24f, hueShift = 0f)))
        assertEquals(GlowStage.Degraded, h.stage)
        assertEquals(GlowMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `decay without active trigger is rejected`() {
        val h = GildedGlowHost()
        h.dispatch(GildedGlowEvent.Decay(300L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GlowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `衰减恰满六百毫秒计衰减完毕`() {
        val h = triggered(0L)
        h.dispatch(GildedGlowEvent.Decay(600L))
        assertEquals(0L, h.state.activeMs)
        assertEquals(1, h.stats.fadedCount)
        assertEquals(GlowMark.FADED, h.lastMark)
    }

    @Test
    fun `综合批次触发衰减钳制非法模式衰减完分项计数回查`() {
        val h = triggered(0L)
        h.dispatch(GildedGlowEvent.Decay(200L))
        h.dispatch(GildedGlowEvent.SetSpec(GlowSpec(intensity = 1.7f, radiusDp = 60f, hueShift = 40f)))
        h.dispatch(GildedGlowEvent.SetMode("SIDEWAYS"))
        h.dispatch(GildedGlowEvent.Decay(700L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(4, s.successCount)
        assertEquals(3, s.clampedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(1, s.fadedCount)
        assertEquals(0, s.ignoredCount)
        assertEquals(0, s.debouncedCount)
        assertEquals(0, s.monotonicCount)
        assertEquals(0, s.rejectedCount)
    }
}
