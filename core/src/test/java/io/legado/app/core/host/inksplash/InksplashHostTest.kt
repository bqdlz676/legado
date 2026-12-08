package io.legado.app.core.host.inksplash

import io.legado.app.core.host.inksplash.InksplashEvent
import io.legado.app.core.host.inksplash.InksplashHost
import io.legado.app.core.host.inksplash.InksplashMark
import io.legado.app.core.host.inksplash.InksplashStage
import io.legado.app.core.host.inksplash.InksplashStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨溅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InksplashHostTest {

    @Test
    fun `fresh host starts empty with no splotches`() {
        val h = InksplashHost()
        assertEquals(InksplashStage.Empty, h.stage)
        assertTrue(h.state.splotches.isEmpty())
        assertEquals(0f, h.state.spreadDeg, 1e-4f)
    }

    @Test
    fun `mid power splash produces six splotches and becomes ready`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(0.5f, 0.5f))
        assertEquals(InksplashStage.Ready, h.stage)
        assertEquals(6, h.state.splotches.size)
        assertEquals(75f, h.state.spreadDeg, 1e-4f)
        assertEquals(0.6f, h.state.splotches[0].radiusMm, 1e-4f)
    }

    @Test
    fun `zero power yields three splotches at minimum spread and radius`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(0f, 0f))
        assertEquals(3, h.state.splotches.size)
        assertEquals(30f, h.state.spreadDeg, 1e-4f)
        assertEquals(0.3f, h.state.splotches[0].radiusMm, 1e-4f)
    }

    @Test
    fun `full power yields nine splotches at maximum spread and radius`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(1f, 1f))
        assertEquals(9, h.state.splotches.size)
        assertEquals(120f, h.state.spreadDeg, 1e-4f)
        assertEquals(1.5f, h.state.splotches[0].radiusMm, 1e-4f)
    }

    @Test
    fun `negative power and over one roughness are clamped and degraded`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(-0.2f, 1.4f))
        assertEquals(0.3f, h.state.splotches[0].radiusMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InksplashStage.Degraded, h.stage)
        assertEquals(InksplashMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `angles run uniformly from zero to spread degree`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(0.5f, 0.5f))
        assertEquals(0f, h.state.splotches.first().angleDeg, 1e-4f)
        assertEquals(75f, h.state.splotches.last().angleDeg, 1e-4f)
        assertEquals(15f, h.state.splotches[1].angleDeg, 1e-4f)
    }

    @Test
    fun `repeated identical splash is idempotent and keeps state`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(0.5f, 0.5f))
        val before = h.state.splotches.size
        h.dispatch(InksplashEvent.Splash(0.5f, 0.5f))
        assertEquals(before, h.state.splotches.size)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InksplashMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `different roughness after same power still regenerates splotches`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(0.5f, 0.5f))
        h.dispatch(InksplashEvent.Splash(0.5f, 0.9f))
        assertEquals(0.3f + 0.5f * 0.9f * 1.2f, h.state.splotches[0].radiusMm, 1e-4f)
        assertEquals(2, h.stats.successCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(0.8f, 0.6f))
        h.dispatch(InksplashEvent.Reset)
        assertEquals(InksplashStage.Empty, h.stage)
        assertTrue(h.state.splotches.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite power enters failed and later events are rejected`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(Float.NaN, 0.5f))
        assertEquals(InksplashStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InksplashEvent.Splash(0.5f, 0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksplashMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite roughness enters failed`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(0.5f, Float.POSITIVE_INFINITY))
        assertEquals(InksplashStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(1.4f, -0.3f))
        h.dispatch(InksplashEvent.Splash(1.4f, -0.3f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InksplashStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped splash still lands in ready when no earlier degradation`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(0.5f, 0.5f))
        assertFalse(h.state.splotches.isEmpty())
        assertEquals(InksplashStage.Ready, h.stage)
    }

    @Test
    fun `failed reason names splash params`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(Float.NaN, 0.5f))
        assertTrue(h.reason!!.contains("溅射参数"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InksplashHost()
        h.dispatch(InksplashEvent.Splash(0.5f, Float.POSITIVE_INFINITY))
        h.dispatch(InksplashEvent.Reset)
        assertEquals(InksplashStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InksplashMark.PLAIN, h.lastMark)
    }
}
