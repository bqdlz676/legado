package io.legado.app.core.host.inkverdaccio

import io.legado.app.core.host.inkverdaccio.InkverdaccioEvent
import io.legado.app.core.host.inkverdaccio.InkverdaccioHost
import io.legado.app.core.host.inkverdaccio.InkverdaccioMark
import io.legado.app.core.host.inkverdaccio.InkverdaccioStage
import io.legado.app.core.host.inkverdaccio.InkverdaccioStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 混算单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkverdaccioHostTest {

    private fun host() = InkverdaccioHost()

    @Test
    fun `initial state is empty with black result`() {
        val h = host()
        assertNull(h.state.base)
        assertNull(h.state.overlay)
        assertEquals(0, h.state.result.r)
        assertEquals(0, h.state.result.g)
        assertEquals(0, h.state.result.b)
        assertEquals(InkverdaccioStage.Empty, h.stage)
    }

    @Test
    fun `set base leaves ready and result equals base`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 10, g = 20, b = 30))
        assertNotNull(h.state.base)
        assertEquals(10, h.state.result.r)
        assertEquals(20, h.state.result.g)
        assertEquals(30, h.state.result.b)
        assertEquals(InkverdaccioMark.PLAIN, h.lastMark)
        assertEquals(InkverdaccioStage.Ready, h.stage)
    }

    @Test
    fun `half opacity blend black over white yields gray 128`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 0, g = 0, b = 0))
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 255, g = 255, b = 255, opacity = 0.5f))
        assertEquals(128, h.state.result.r)
        assertEquals(128, h.state.result.g)
        assertEquals(128, h.state.result.b)
    }

    @Test
    fun `full opacity returns overlay exactly`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 10, g = 20, b = 30))
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 200, g = 100, b = 50, opacity = 1f))
        assertEquals(200, h.state.result.r)
        assertEquals(100, h.state.result.g)
        assertEquals(50, h.state.result.b)
    }

    @Test
    fun `zero opacity returns base exactly`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 10, g = 20, b = 30))
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 200, g = 100, b = 50, opacity = 0f))
        assertEquals(10, h.state.result.r)
        assertEquals(20, h.state.result.g)
        assertEquals(30, h.state.result.b)
    }

    @Test
    fun `quarter opacity blend keeps red three quarters and blue quarter`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 255, g = 0, b = 0))
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 0, g = 0, b = 255, opacity = 0.25f))
        // 255×0.75 = 191.25 → 191；255×0.25 = 63.75 → 64
        assertEquals(191, h.state.result.r)
        assertEquals(0, h.state.result.g)
        assertEquals(64, h.state.result.b)
    }

    @Test
    fun `out of range channels clamped to bounds`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 300, g = -20, b = 128))
        assertEquals(255, h.state.result.r)
        assertEquals(0, h.state.result.g)
        assertEquals(128, h.state.result.b)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkverdaccioMark.CLAMPED, h.lastMark)
        assertEquals(InkverdaccioStage.Degraded, h.stage)
    }

    @Test
    fun `out of range opacity clamped to zero and one`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 0, g = 0, b = 0))
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 255, g = 255, b = 255, opacity = 1.6f))
        assertEquals(255, h.state.result.r)
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 255, g = 255, b = 255, opacity = -0.4f))
        assertEquals(0, h.state.result.r)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkverdaccioStage.Degraded, h.stage)
    }

    @Test
    fun `nan opacity rejected and state untouched`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 10, g = 20, b = 30))
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 200, g = 100, b = 50, opacity = Float.NaN))
        assertNull(h.state.overlay)
        assertEquals(10, h.state.result.r)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkverdaccioMark.REJECTED, h.lastMark)
        assertEquals(InkverdaccioStage.Degraded, h.stage)
    }

    @Test
    fun `overlay before base blends after base arrives`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 255, g = 255, b = 255, opacity = 0.5f))
        assertEquals(InkverdaccioStage.Empty, h.stage)
        h.dispatch(InkverdaccioEvent.SetBase(r = 0, g = 0, b = 0))
        assertEquals(128, h.state.result.r)
        assertEquals(InkverdaccioStage.Ready, h.stage)
    }

    @Test
    fun `result channels always within range at extremes`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 255, g = 255, b = 255))
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 0, g = 0, b = 0, opacity = 1f))
        assertEquals(0, h.state.result.r)
        assertEquals(0, h.state.result.g)
        assertEquals(0, h.state.result.b)
    }

    @Test
    fun `reset restores empty snapshot and keeps stats`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 10, g = 20, b = 30))
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 200, g = 100, b = 50, opacity = 0.5f))
        h.dispatch(InkverdaccioEvent.Reset)
        assertNull(h.state.base)
        assertNull(h.state.overlay)
        assertEquals(0, h.state.result.r)
        assertEquals(InkverdaccioMark.CLEARED, h.lastMark)
        assertEquals(InkverdaccioStage.Empty, h.stage)
        assertFalse(h.stats.eventTotal == 0)
    }

    @Test
    fun `stats snapshot keys and empty stats`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 1, g = 2, b = 3))
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(1, snap["eventTotal"])
        val empty = InkverdaccioStats.Empty
        assertEquals(0, empty.eventTotal)
        assertFalse(empty.snapshot().values.any { it != 0 })
    }

    @Test
    fun `infinite opacity rejected and state untouched`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 10, g = 20, b = 30))
        h.dispatch(InkverdaccioEvent.SetOverlay(r = 200, g = 100, b = 50, opacity = Float.POSITIVE_INFINITY))
        assertNull(h.state.overlay)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkverdaccioMark.REJECTED, h.lastMark)
    }

    @Test
    fun `channel values at zero and two fifty five stay plain`() {
        val h = host()
        h.dispatch(InkverdaccioEvent.SetBase(r = 0, g = 255, b = 128))
        assertEquals(0, h.state.result.r)
        assertEquals(255, h.state.result.g)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(InkverdaccioMark.PLAIN, h.lastMark)
    }
}
