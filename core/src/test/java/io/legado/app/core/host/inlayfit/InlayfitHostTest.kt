package io.legado.app.core.host.inlayfit

import io.legado.app.core.host.inlayfit.FitQuery
import io.legado.app.core.host.inlayfit.InlayfitHost
import io.legado.app.core.host.inlayfit.InlayfitStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 平齐度单测：逐条对照判据，断言均为具体值——改坏行为即变红。
 */
class InlayfitHostTest {

    private fun run(host: InlayfitHost, t: Int, c: Int, d: Int, nowMs: Long = 0L) {
        host.evaluate(FitQuery(t, c, d, nowMs))
    }

    @Test
    fun `zero protrusion is flush ready`() {
        val h = InlayfitHost()
        run(h, 10, 3, 10)
        assertEquals(InlayfitStage.Ready, h.stage)
        assertEquals(0, h.state.protrusion)
        assertTrue(h.state.flush)
        assertEquals(10, h.state.suggestedDepth)
    }

    @Test
    fun `positive one protrusion is flush boundary`() {
        val h = InlayfitHost()
        run(h, 10, 3, 9)
        assertEquals(InlayfitStage.Ready, h.stage)
        assertEquals(1, h.state.protrusion)
        assertTrue(h.state.flush)
    }

    @Test
    fun `negative one protrusion is flush boundary`() {
        val h = InlayfitHost()
        run(h, 10, 3, 11)
        assertEquals(InlayfitStage.Ready, h.stage)
        assertEquals(-1, h.state.protrusion)
        assertTrue(h.state.flush)
    }

    @Test
    fun `proud three degrades and keeps suggested depth`() {
        val h = InlayfitHost()
        run(h, 10, 3, 7)
        assertEquals(InlayfitStage.Degraded, h.stage)
        assertEquals(3, h.state.protrusion)
        assertFalse(h.state.flush)
        assertEquals(10, h.state.suggestedDepth)
        assertEquals("高出封面，需压深", h.state.reason)
    }

    @Test
    fun `recessed three degrades`() {
        val h = InlayfitHost()
        run(h, 10, 3, 13)
        assertEquals(InlayfitStage.Degraded, h.stage)
        assertEquals(-3, h.state.protrusion)
        assertFalse(h.state.flush)
        assertEquals("下陷过深，需抬升", h.state.reason)
    }

    @Test
    fun `suggested depth equals inlay thickness`() {
        val h = InlayfitHost()
        run(h, 12, 4, 12)
        assertEquals(12, h.state.suggestedDepth)
    }

    @Test
    fun `zero thickness is empty`() {
        val h = InlayfitHost()
        run(h, 0, 3, 0)
        assertEquals(InlayfitStage.Empty, h.stage)
        assertFalse(h.state.flush)
    }

    @Test
    fun `zero cover thickness fails`() {
        val h = InlayfitHost()
        run(h, 10, 0, 10)
        assertEquals(InlayfitStage.Failed, h.stage)
    }

    @Test
    fun `negative cover thickness fails`() {
        val h = InlayfitHost()
        run(h, 10, -2, 10)
        assertEquals(InlayfitStage.Failed, h.stage)
    }

    @Test
    fun `negative inlay thickness fails`() {
        val h = InlayfitHost()
        run(h, -1, 3, 0)
        assertEquals(InlayfitStage.Failed, h.stage)
    }

    @Test
    fun `negative embed depth fails`() {
        val h = InlayfitHost()
        run(h, 10, 3, -2)
        assertEquals(InlayfitStage.Failed, h.stage)
    }

    @Test
    fun `stats count each stage separately`() {
        val h = InlayfitHost()
        run(h, 10, 3, 10)
        run(h, 10, 3, 7)
        run(h, 0, 3, 0)
        run(h, 10, 0, 10)
        assertEquals(4, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.failedCount)
        assertEquals(1, h.stats.flushCount)
    }

    @Test
    fun `abs helper returns absolute integer`() {
        assertEquals(5, InlayfitHost.abs(-5))
        assertEquals(5, InlayfitHost.abs(5))
        assertEquals(0, InlayfitHost.abs(0))
    }

    @Test
    fun `flush tolerance constant is one`() {
        assertEquals(1, FLUSH_TOLERANCE)
    }

    @Test
    fun `protrusion accumulates signed value in stats`() {
        val h = InlayfitHost()
        run(h, 10, 3, 9)
        run(h, 10, 3, 13)
        assertEquals(-2, h.stats.totalProtrusion)
    }
}
