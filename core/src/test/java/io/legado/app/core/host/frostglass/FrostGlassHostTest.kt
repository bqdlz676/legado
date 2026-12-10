package io.legado.app.core.host.frostglass

import io.legado.app.core.host.frostglass.FrostGlassEvent
import io.legado.app.core.host.frostglass.FrostGlassMark
import io.legado.app.core.host.frostglass.FrostGlassStage
import io.legado.app.core.host.frostglass.FrostGlassStats
import io.legado.app.core.host.frostglass.FrostGlassHost
import io.legado.app.core.host.frostglass.GlassMode
import io.legado.app.core.host.frostglass.GlassSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨砂毛玻璃状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 浮点断言统一带 1e-4f 容差，禁裸 == 比 Float。
 */
class FrostGlassHostTest {

    private val eps = 1e-4f

    private fun host() = FrostGlassHost()

    private fun spec(mode: GlassMode): GlassSpec {
        val h = FrostGlassHost()
        h.dispatch(FrostGlassEvent.SetMode(mode))
        return h.state.spec
    }

    @Test
    fun `initial state is empty sentinel with zero spec`() {
        val h = host()
        assertEquals(FrostGlassStage.Empty, h.stage)
        assertEquals(GlassMode.NONE, h.state.mode)
        assertEquals(0f, h.state.spec.blurRadiusDp, eps)
        assertEquals(0f, h.state.spec.tintAlpha, eps)
        assertEquals(1f, h.state.spec.saturate, eps)
        assertTrue(h.state.supported)
    }

    @Test
    fun `builtin specs match four mode constants`() {
        val light = spec(GlassMode.LIGHT)
        assertEquals(6f, light.blurRadiusDp, eps)
        assertEquals(0.10f, light.tintAlpha, eps)
        assertEquals(1.05f, light.saturate, eps)
        assertEquals(0.12f, light.borderAlpha, eps)

        val medium = spec(GlassMode.MEDIUM)
        assertEquals(12f, medium.blurRadiusDp, eps)
        assertEquals(0.18f, medium.tintAlpha, eps)
        assertEquals(1.15f, medium.saturate, eps)
        assertEquals(0.18f, medium.borderAlpha, eps)

        val heavy = spec(GlassMode.HEAVY)
        assertEquals(20f, heavy.blurRadiusDp, eps)
        assertEquals(0.26f, heavy.tintAlpha, eps)
        assertEquals(1.25f, heavy.saturate, eps)
        assertEquals(0.24f, heavy.borderAlpha, eps)

        val none = spec(GlassMode.NONE)
        assertEquals(0f, none.blurRadiusDp, eps)
        assertEquals(0f, none.tintAlpha, eps)
        assertEquals(1f, none.saturate, eps)
        assertEquals(0f, none.borderAlpha, eps)
    }

    @Test
    fun `custom spec overrides builtin keeps mode and counts overridden`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(8f, 0.20f, 1.20f, 0.20f)))
        assertEquals(GlassMode.MEDIUM, h.state.mode)
        assertEquals(8f, h.state.spec.blurRadiusDp, eps)
        assertEquals(0.20f, h.state.spec.tintAlpha, eps)
        assertEquals(1.20f, h.state.spec.saturate, eps)
        assertEquals(1, h.stats.overriddenCount)
        assertEquals(FrostGlassMark.OVERRIDDEN, h.lastMark)
    }

    @Test
    fun `spec fields clamp upper bounds and count clamped`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(40f, 0.90f, 1.80f, 0.50f)))
        assertEquals(32f, h.state.spec.blurRadiusDp, eps)
        assertEquals(0.50f, h.state.spec.tintAlpha, eps)
        assertEquals(1.50f, h.state.spec.saturate, eps)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FrostGlassMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `spec fields clamp lower bounds and count clamped`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(-5f, -0.10f, 0.50f, 0f)))
        assertEquals(0f, h.state.spec.blurRadiusDp, eps)
        assertEquals(0f, h.state.spec.tintAlpha, eps)
        assertEquals(1f, h.state.spec.saturate, eps)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `unsupported device falls back to none and counts fallback`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.HEAVY))
        h.dispatch(FrostGlassEvent.SetSupported(false))
        assertEquals(GlassMode.NONE, h.state.mode)
        assertEquals(0f, h.state.spec.blurRadiusDp, eps)
        assertEquals(0f, h.state.spec.tintAlpha, eps)
        assertFalse(h.state.supported)
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(FrostGlassStage.Degraded, h.stage)
        assertEquals(FrostGlassMark.FALLBACK, h.lastMark)
    }

    @Test
    fun `set mode stays fallback when unsupported`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetSupported(false))
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        assertEquals(GlassMode.NONE, h.state.mode)
        assertEquals(1, h.stats.fallbackCount)
    }

    @Test
    fun `heavy blur auto down one tier from heavy and counts auto down`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.HEAVY))
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(20f, 0.20f, 1.20f, 0.20f)))
        assertEquals(GlassMode.MEDIUM, h.state.mode)
        assertEquals(1, h.stats.autoDownCount)
        assertEquals(FrostGlassMark.AUTODOWN, h.lastMark)
    }

    @Test
    fun `auto down from light reaches none`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.LIGHT))
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(18f, 0.20f, 1.20f, 0.20f)))
        assertEquals(GlassMode.NONE, h.state.mode)
        assertEquals(1, h.stats.autoDownCount)
    }

    @Test
    fun `cached spec reused after returning to mode`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(9f, 0.22f, 1.18f, 0.16f)))
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.NONE))
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        assertEquals(9f, h.state.spec.blurRadiusDp, eps)
        assertEquals(0.22f, h.state.spec.tintAlpha, eps)
        assertEquals(1, h.stats.cachedCount)
        assertEquals(FrostGlassMark.CACHED, h.lastMark)
    }

    @Test
    fun `re enabling supported restores saved mode`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        h.dispatch(FrostGlassEvent.SetSupported(false))
        h.dispatch(FrostGlassEvent.SetSupported(true))
        assertEquals(GlassMode.MEDIUM, h.state.mode)
        assertTrue(h.state.supported)
        assertEquals(FrostGlassStage.Degraded, h.stage)
    }

    @Test
    fun `non finite spec fails with reason`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(Float.NaN, 0.2f, 1.2f, 0.1f)))
        assertEquals(FrostGlassStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.HEAVY))
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(10f, 0.2f, 1.2f, 0.1f)))
        h.dispatch(FrostGlassEvent.Reset)
        assertEquals(FrostGlassStage.Empty, h.stage)
        assertEquals(GlassMode.NONE, h.state.mode)
        assertEquals(0f, h.state.spec.blurRadiusDp, eps)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(40f, 0.9f, 1.8f, 0.2f)))
        h.dispatch(FrostGlassEvent.SetSupported(false))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["fallbackCount"])
        val emptySnap = FrostGlassStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed stage rejects later events`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(Float.POSITIVE_INFINITY, 0.2f, 1.2f, 0.1f)))
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.LIGHT))
        assertEquals(FrostGlassStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `阈值恰十六不降档边界上限保留不钳制`() {
        val atThreshold = host()
        atThreshold.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        atThreshold.dispatch(FrostGlassEvent.SetSpec(GlassSpec(16f, 0.20f, 1.20f, 0.10f)))
        assertEquals(GlassMode.MEDIUM, atThreshold.state.mode)
        assertEquals(0, atThreshold.stats.autoDownCount)

        val bounds = host()
        bounds.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        bounds.dispatch(FrostGlassEvent.SetSpec(GlassSpec(32f, 0.50f, 1.50f, 0.20f)))
        assertEquals(32f, bounds.state.spec.blurRadiusDp, eps)
        assertEquals(0.50f, bounds.state.spec.tintAlpha, eps)
        assertEquals(1.50f, bounds.state.spec.saturate, eps)
        assertEquals(0, bounds.stats.clampedCount)
    }

    @Test
    fun `综合批次覆盖回落恢复降档计数回查`() {
        val h = host()
        h.dispatch(FrostGlassEvent.SetMode(GlassMode.MEDIUM))
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(9f, 0.22f, 1.18f, 0.16f)))
        h.dispatch(FrostGlassEvent.SetSupported(false))
        h.dispatch(FrostGlassEvent.SetSupported(true))
        h.dispatch(FrostGlassEvent.SetSpec(GlassSpec(18f, 0.22f, 1.18f, 0.16f)))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(5, s.successCount)
        // 两条 SetSpec 各计 overridden（Host.kt:193）→ 2
        assertEquals(2, s.overriddenCount)
        assertEquals(1, s.fallbackCount)
        assertEquals(1, s.autoDownCount)
        assertEquals(0, s.cachedCount)
        assertEquals(0, s.clampedCount)
        assertEquals(0, s.rejectedCount)
        assertEquals(0, s.invalidCount)

        h.dispatch(FrostGlassEvent.Reset)
        assertEquals(5, h.stats.eventTotal)
        assertEquals(FrostGlassStage.Empty, h.stage)
    }
}
