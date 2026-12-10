package io.legado.app.core.host.inkfresco

import io.legado.app.core.host.inkfresco.FrescoMark
import io.legado.app.core.host.inkfresco.FrescoStage
import io.legado.app.core.host.inkfresco.InkfrescoEvent
import io.legado.app.core.host.inkfresco.InkfrescoHost
import io.legado.app.core.host.inkfresco.InkfrescoStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨壁画状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkfrescoHostTest {

    @Test
    fun `fresh host starts empty with zero layering and no peeling`() {
        val h = InkfrescoHost()
        assertEquals(FrescoStage.Empty, h.stage)
        assertEquals(0f, h.state.layering, 1e-4f)
        assertFalse(h.state.peeling)
        assertEquals(1, h.state.spec.panelCount)
        assertEquals(0.1f, h.state.spec.pigmentDepthMm, 1e-4f)
    }

    @Test
    fun `set panels seeds condition and lands ready`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(12))
        assertEquals(FrescoStage.Ready, h.stage)
        assertEquals(12, h.state.spec.panelCount)
        assertEquals(0.5167f, h.state.layering, 1e-2f)
    }

    @Test
    fun `panels out of range clamps to bounds`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(0))
        assertEquals(1, h.state.spec.panelCount)
        h.dispatch(InkfrescoEvent.SetPanels(20))
        assertEquals(12, h.state.spec.panelCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(FrescoMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `pigment depth out of range clamps to bounds`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(6))
        h.dispatch(InkfrescoEvent.SetPigment(-0.2f))
        assertEquals(0.1f, h.state.spec.pigmentDepthMm, 1e-4f)
        h.dispatch(InkfrescoEvent.SetPigment(5.0f))
        assertEquals(3.0f, h.state.spec.pigmentDepthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `shallow pigment flags peeling and counts it`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(6))
        h.dispatch(InkfrescoEvent.SetPigment(0.1f))
        assertEquals(0.2667f, h.state.layering, 1e-2f)
        assertTrue(h.state.peeling)
        assertEquals(1, h.stats.peelingCount)
        assertEquals(FrescoMark.PEELING, h.lastMark)
        assertEquals(FrescoStage.Degraded, h.stage)
    }

    @Test
    fun `set pigment before panels set is rejected and stays empty`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPigment(1.5f))
        assertEquals(FrescoStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FrescoMark.REJECTED, h.lastMark)
        assertEquals(0.1f, h.state.spec.pigmentDepthMm, 1e-4f)
    }

    @Test
    fun `repeating same panels and pigment is idempotent and keeps state`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(6))
        h.dispatch(InkfrescoEvent.SetPigment(1.5f))
        h.dispatch(InkfrescoEvent.SetPanels(6))
        h.dispatch(InkfrescoEvent.SetPigment(1.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(FrescoMark.IDEMPOTENT, h.lastMark)
        assertEquals(1.5f, h.state.spec.pigmentDepthMm, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped panel count still counts clamped not idempotent`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(0))
        h.dispatch(InkfrescoEvent.SetPanels(0))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `pigment at exactly half millimeter does not peel`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(6))
        h.dispatch(InkfrescoEvent.SetPigment(0.5f))
        assertFalse(h.state.peeling)
        assertEquals(0, h.stats.peelingCount)
    }

    @Test
    fun `layering blends panel and depth terms`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(6))
        h.dispatch(InkfrescoEvent.SetPigment(1.5f))
        assertEquals(0.5f, h.state.layering, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(6))
        h.dispatch(InkfrescoEvent.SetPigment(0.1f))
        h.dispatch(InkfrescoEvent.Reset)
        assertEquals(FrescoStage.Empty, h.stage)
        assertFalse(h.state.peeling)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite pigment enters failed and later events are rejected`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(6))
        h.dispatch(InkfrescoEvent.SetPigment(Float.NaN))
        assertEquals(FrescoStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkfrescoEvent.SetPanels(4))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FrescoMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(0))
        h.dispatch(InkfrescoEvent.SetPanels(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkfrescoStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names pigment field`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(6))
        h.dispatch(InkfrescoEvent.SetPigment(Float.NaN))
        assertTrue(h.reason!!.contains("颜料"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkfrescoHost()
        h.dispatch(InkfrescoEvent.SetPanels(6))
        h.dispatch(InkfrescoEvent.SetPigment(Float.POSITIVE_INFINITY))
        h.dispatch(InkfrescoEvent.Reset)
        assertEquals(FrescoStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(FrescoMark.PLAIN, h.lastMark)
    }
}
