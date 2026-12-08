package io.legado.app.core.host.inkpine

import io.legado.app.core.host.inkpine.InkpineEvent
import io.legado.app.core.host.inkpine.InkpineHost
import io.legado.app.core.host.inkpine.InkpineMark
import io.legado.app.core.host.inkpine.InkpineStage
import io.legado.app.core.host.inkpine.InkpineStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨松状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkpineHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InkpineHost()
        assertEquals(InkpineStage.Empty, h.stage)
        assertEquals(0f, h.state.vigor, 1e-4f)
        assertFalse(h.state.rigid)
    }

    @Test
    fun `full layers and dryness yields ready full vigor`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetLayers(9))
        h.dispatch(InkpineEvent.SetDryness(1f))
        assertEquals(InkpineStage.Ready, h.stage)
        assertEquals(1.0f, h.state.vigor, 1e-4f)
        assertFalse(h.state.rigid)
    }

    @Test
    fun `low vigor turns rigid and degrades`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetLayers(2))
        h.dispatch(InkpineEvent.SetDryness(0f))
        assertTrue(h.state.rigid)
        assertEquals(1, h.stats.rigidCount)
        assertEquals(InkpineMark.RIGID, h.lastMark)
        assertEquals(InkpineStage.Degraded, h.stage)
    }

    @Test
    fun `rigid boundary excludes exactly zero three vigor`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetLayers(2))
        h.dispatch(InkpineEvent.SetDryness(0.377778f))
        assertEquals(0.3f, h.state.vigor, 1e-3f)
        assertFalse(h.state.rigid)
    }

    @Test
    fun `just below rigid boundary turns rigid`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetLayers(2))
        h.dispatch(InkpineEvent.SetDryness(0.1f))
        assertTrue(h.state.rigid)
    }

    @Test
    fun `layers below min and above max are clamped and degraded`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetLayers(-1))
        assertEquals(2, h.state.spec.branchLayers)
        h.dispatch(InkpineEvent.SetLayers(10))
        assertEquals(9, h.state.spec.branchLayers)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkpineStage.Degraded, h.stage)
    }

    @Test
    fun `dryness below min and above max are clamped and degraded`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetLayers(9))
        h.dispatch(InkpineEvent.SetDryness(-0.2f))
        assertEquals(0f, h.state.spec.inkDryness, 1e-4f)
        h.dispatch(InkpineEvent.SetDryness(1.3f))
        assertEquals(1f, h.state.spec.inkDryness, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkpineStage.Degraded, h.stage)
    }

    @Test
    fun `repeated identical layers is idempotent`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetLayers(9))
        h.dispatch(InkpineEvent.SetDryness(1f))
        h.dispatch(InkpineEvent.SetLayers(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkpineMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical dryness is idempotent`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetLayers(9))
        h.dispatch(InkpineEvent.SetDryness(1f))
        h.dispatch(InkpineEvent.SetDryness(1f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkpineMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting dryness before layers stays empty`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetDryness(0.5f))
        assertEquals(InkpineStage.Empty, h.stage)
        assertEquals(0.5f, h.state.spec.inkDryness, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetLayers(9))
        h.dispatch(InkpineEvent.SetDryness(1f))
        h.dispatch(InkpineEvent.Reset)
        assertEquals(InkpineStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite dryness enters failed and later events are rejected`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetDryness(Float.NEGATIVE_INFINITY))
        assertEquals(InkpineStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkpineEvent.SetLayers(9))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite dryness counts failed`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetDryness(Float.NaN))
        assertEquals(InkpineStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetLayers(10))
        h.dispatch(InkpineEvent.SetDryness(1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkpineStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names dryness field`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetDryness(Float.NaN))
        assertTrue(h.reason!!.contains("墨枯度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkpineHost()
        h.dispatch(InkpineEvent.SetDryness(Float.POSITIVE_INFINITY))
        h.dispatch(InkpineEvent.Reset)
        assertEquals(InkpineStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkpineMark.PLAIN, h.lastMark)
    }
}
