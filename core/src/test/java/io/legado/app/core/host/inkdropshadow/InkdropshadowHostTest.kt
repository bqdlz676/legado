package io.legado.app.core.host.inkdropshadow

import io.legado.app.core.host.inkdropshadow.DropshadowEvent
import io.legado.app.core.host.inkdropshadow.InkdropshadowHost
import io.legado.app.core.host.inkdropshadow.DropshadowMark
import io.legado.app.core.host.inkdropshadow.DropshadowStage
import io.legado.app.core.host.inkdropshadow.InkdropshadowStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨滴投影状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkdropshadowHostTest {

    @Test
    fun `fresh host starts empty at full opacity`() {
        val h = InkdropshadowHost()
        assertEquals(DropshadowStage.Empty, h.stage)
        assertTrue(h.state.shadows.isEmpty())
        assertEquals(1f, h.state.opacity, 1e-4f)
    }

    @Test
    fun `drop adds one shadow and becomes ready`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(0.3f, 0.6f, 0.2f))
        assertEquals(DropshadowStage.Ready, h.stage)
        assertEquals(1, h.state.shadows.size)
        assertEquals(0.3f, h.state.shadows[0].cx, 1e-4f)
    }

    @Test
    fun `negative coordinates are clamped to zero`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(-0.2f, -0.4f, 0.2f))
        assertEquals(0f, h.state.shadows[0].cx, 1e-4f)
        assertEquals(0f, h.state.shadows[0].cy, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(DropshadowStage.Degraded, h.stage)
    }

    @Test
    fun `coordinates above one and radius above half are clamped`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(1.4f, 1.2f, 0.8f))
        assertEquals(1f, h.state.shadows[0].cx, 1e-4f)
        assertEquals(1f, h.state.shadows[0].cy, 1e-4f)
        assertEquals(0.5f, h.state.shadows[0].rx, 1e-4f)
        assertEquals(3, h.stats.clampedCount)
    }

    @Test
    fun `fourth drop displaces the earliest shadow`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(0.1f, 0.5f, 0.1f))
        h.dispatch(DropshadowEvent.Drop(0.2f, 0.5f, 0.1f))
        h.dispatch(DropshadowEvent.Drop(0.3f, 0.5f, 0.1f))
        h.dispatch(DropshadowEvent.Drop(0.4f, 0.5f, 0.1f))
        assertEquals(3, h.state.shadows.size)
        assertEquals(1, h.stats.displacedCount)
        assertEquals(DropshadowMark.DISPLACED, h.lastMark)
        assertTrue(h.state.shadows.none { it.cx == 0.1f })
    }

    @Test
    fun `fifth drop displaces two earliest shadows in total`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(0.1f, 0.5f, 0.1f))
        h.dispatch(DropshadowEvent.Drop(0.2f, 0.5f, 0.1f))
        h.dispatch(DropshadowEvent.Drop(0.3f, 0.5f, 0.1f))
        h.dispatch(DropshadowEvent.Drop(0.4f, 0.5f, 0.1f))
        h.dispatch(DropshadowEvent.Drop(0.5f, 0.5f, 0.1f))
        assertEquals(3, h.state.shadows.size)
        assertEquals(2, h.stats.displacedCount)
    }

    @Test
    fun `positive fade lowers opacity`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Fade(0.3f))
        assertEquals(0.7f, h.state.opacity, 1e-4f)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `zero and negative fade are rejected`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Fade(0f))
        h.dispatch(DropshadowEvent.Fade(-0.2f))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(DropshadowMark.REJECTED, h.lastMark)
        assertEquals(1f, h.state.opacity, 1e-4f)
    }

    @Test
    fun `fading to zero clears shadows and counts cleared`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(0.2f, 0.2f, 0.1f))
        h.dispatch(DropshadowEvent.Drop(0.7f, 0.7f, 0.1f))
        h.dispatch(DropshadowEvent.Fade(1f))
        assertTrue(h.state.shadows.isEmpty())
        assertEquals(0f, h.state.opacity, 1e-4f)
        assertEquals(1, h.stats.clearedCount)
        assertEquals(DropshadowMark.CLEARED, h.lastMark)
        assertEquals(DropshadowStage.Empty, h.stage)
    }

    @Test
    fun `shadows are sorted ascending by cx stably`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(0.9f, 0.1f, 0.1f))
        h.dispatch(DropshadowEvent.Drop(0.2f, 0.2f, 0.1f))
        h.dispatch(DropshadowEvent.Drop(0.5f, 0.3f, 0.1f))
        val cxList = h.state.shadows.map { it.cx }
        assertEquals(listOf(0.2f, 0.5f, 0.9f), cxList)
    }

    @Test
    fun `non finite radius enters failed with reason`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(0.3f, 0.3f, Float.POSITIVE_INFINITY))
        assertEquals(DropshadowStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty full opacity and clears degradation`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(1.4f, 0.3f, 0.2f))
        h.dispatch(DropshadowEvent.Fade(0.4f))
        h.dispatch(DropshadowEvent.Reset)
        assertEquals(DropshadowStage.Empty, h.stage)
        assertTrue(h.state.shadows.isEmpty())
        assertEquals(1f, h.state.opacity, 1e-4f)
        assertEquals(0, h.state.shadows.size)
    }

    @Test
    fun `fade overshoot clamps opacity to zero and clears`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(0.4f, 0.4f, 0.1f))
        h.dispatch(DropshadowEvent.Fade(2f))
        assertEquals(0f, h.state.opacity, 1e-4f)
        assertTrue(h.state.shadows.isEmpty())
        assertEquals(1, h.stats.clearedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(0.2f, 0.2f, 0.1f))
        h.dispatch(DropshadowEvent.Fade(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = InkdropshadowStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names drop param`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(0.3f, 0.3f, Float.POSITIVE_INFINITY))
        assertTrue(h.reason!!.contains("落墨"))
    }

    @Test
    fun `non finite fade enters failed`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Fade(Float.NaN))
        assertEquals(DropshadowStage.Failed, h.stage)
        assertTrue(h.reason!!.contains("衰减量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkdropshadowHost()
        h.dispatch(DropshadowEvent.Drop(0.3f, 0.3f, Float.POSITIVE_INFINITY))
        h.dispatch(DropshadowEvent.Reset)
        assertEquals(DropshadowStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(DropshadowMark.PLAIN, h.lastMark)
    }
}
