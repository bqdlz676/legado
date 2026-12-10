package io.legado.app.core.host.inlayglue

import io.legado.app.core.host.inlayglue.GlueQuery
import io.legado.app.core.host.inlayglue.InlayglueHost
import io.legado.app.core.host.inlayglue.InlayglueStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配胶单测：逐条对照判据，断言均为具体值——改坏行为即变红。
 */
class InlayglueHostTest {

    private fun run(host: InlayglueHost, glue: Int, area: Int, nowMs: Long = 0L) {
        host.evaluate(GlueQuery(glue, area, nowMs))
    }

    @Test
    fun `medium density is ready`() {
        val h = InlayglueHost()
        run(h, 500, 1000)
        assertEquals(InlayglueStage.Ready, h.stage)
        // density = 胶量/面积 整数整除（InlayglueHost.kt L60），500/1000 取整为 0。
        assertEquals(0, h.state.density)
        assertFalse(h.state.overflow)
        assertEquals(500, h.state.suggestedGlue)
    }

    @Test
    fun `density seven hundred is ready boundary`() {
        val h = InlayglueHost()
        run(h, 700, 1000)
        assertEquals(InlayglueStage.Ready, h.stage)
        // density = 胶量/面积 整数整除（InlayglueHost.kt L60），700/1000 取整为 0。
        assertEquals(0, h.state.density)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `density seven hundred one overflows`() {
        val h = InlayglueHost()
        run(h, 701, 1000)
        assertEquals(InlayglueStage.Degraded, h.stage)
        assertEquals(701, h.state.density)
        assertTrue(h.state.overflow)
    }

    @Test
    fun `dense glue reports overflow`() {
        val h = InlayglueHost()
        run(h, 800, 1000)
        assertEquals(InlayglueStage.Degraded, h.stage)
        assertEquals(800, h.state.density)
        assertTrue(h.state.overflow)
    }

    @Test
    fun `zero glue is empty and keeps suggestion`() {
        val h = InlayglueHost()
        run(h, 0, 1000)
        assertEquals(InlayglueStage.Empty, h.stage)
        assertEquals(0, h.state.density)
        assertFalse(h.state.overflow)
        assertEquals(500, h.state.suggestedGlue)
    }

    @Test
    fun `negative glue fails`() {
        val h = InlayglueHost()
        run(h, -1, 1000)
        assertEquals(InlayglueStage.Failed, h.stage)
    }

    @Test
    fun `glue over upper bound fails`() {
        val h = InlayglueHost()
        run(h, 1001, 1000)
        assertEquals(InlayglueStage.Failed, h.stage)
    }

    @Test
    fun `negative area fails`() {
        val h = InlayglueHost()
        run(h, 500, -1)
        assertEquals(InlayglueStage.Failed, h.stage)
    }

    @Test
    fun `zero area fails to guard division`() {
        val h = InlayglueHost()
        run(h, 500, 0)
        assertEquals(InlayglueStage.Failed, h.stage)
        assertEquals(0, h.state.density)
    }

    @Test
    fun `suggested glue scales with area`() {
        val h = InlayglueHost()
        run(h, 500, 500)
        assertEquals(250, h.state.suggestedGlue)
    }

    @Test
    fun `suggested glue clamps to upper bound`() {
        val h = InlayglueHost()
        run(h, 500, 3000)
        assertEquals(1000, h.state.suggestedGlue)
    }

    @Test
    fun `density floors integer division`() {
        val h = InlayglueHost()
        run(h, 701, 3)
        assertEquals(233, h.state.density)
    }

    @Test
    fun `stats count each stage separately`() {
        val h = InlayglueHost()
        run(h, 500, 1000)
        run(h, 800, 1000)
        run(h, 0, 1000)
        run(h, -1, 1000)
        assertEquals(4, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.failedCount)
        assertEquals(1, h.stats.overflowCount)
    }

    @Test
    fun `average density guards zero area`() {
        val h = InlayglueHost()
        assertEquals(0, h.stats.averageDensity())
    }

    @Test
    fun `average density averages accumulated glue`() {
        val h = InlayglueHost()
        run(h, 800, 2)
        run(h, 400, 2)
        assertEquals(1200, h.stats.totalGlue)
        assertEquals(4, h.stats.totalArea)
        assertEquals(300, h.stats.averageDensity())
    }

    @Test
    fun `companion suggestion matches host suggestion`() {
        assertEquals(250, InlayglueHost.suggestedFor(500))
        assertEquals(1000, InlayglueHost.suggestedFor(3000))
        assertEquals(0, InlayglueHost.suggestedFor(0))
    }
}
