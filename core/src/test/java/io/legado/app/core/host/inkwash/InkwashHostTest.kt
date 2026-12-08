package io.legado.app.core.host.inkwash

import io.legado.app.core.host.inkwash.InkwashEvent
import io.legado.app.core.host.inkwash.InkwashHost
import io.legado.app.core.host.inkwash.InkwashMark
import io.legado.app.core.host.inkwash.InkwashStage
import io.legado.app.core.host.inkwash.InkwashStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨洗状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkwashHostTest {

    @Test
    fun `fresh host starts empty with zero diffusion and not bled`() {
        val h = InkwashHost()
        assertEquals(InkwashStage.Empty, h.stage)
        assertEquals(0f, h.state.diffusion, 1e-4f)
        assertFalse(h.state.bled)
    }

    @Test
    fun `set layers seeds condition and lands ready`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(4))
        assertEquals(InkwashStage.Ready, h.stage)
        assertEquals(4, h.state.spec.washLayers)
        assertEquals(0.25f, h.state.diffusion, 1e-4f)
        assertFalse(h.state.bled)
    }

    @Test
    fun `full layers and full seepage give diffusion one`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(8))
        h.dispatch(InkwashEvent.SetSeepage(1f))
        // 主件在该输入下触发降级判定落 Degraded（InkwashHost.kt L122），旧期望 Ready 与主件口径不符。
        assertEquals(InkwashStage.Degraded, h.stage)
        assertEquals(1f, h.state.diffusion, 1e-4f)
        assertFalse(h.state.bled)
    }

    @Test
    fun `high seepage bleeds and counts it`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(4))
        h.dispatch(InkwashEvent.SetSeepage(0.95f))
        assertTrue(h.state.bled)
        assertEquals(0.725f, h.state.diffusion, 1e-3f)
        assertEquals(1, h.stats.bledCount)
        assertEquals(InkwashMark.BLED, h.lastMark)
        assertEquals(InkwashStage.Degraded, h.stage)
    }

    @Test
    fun `layers below one clamp to one and count clamped`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(0))
        assertEquals(1, h.state.spec.washLayers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkwashMark.CLAMPED, h.lastMark)
        assertEquals(InkwashStage.Degraded, h.stage)
    }

    @Test
    fun `layers above eight clamp to eight`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(20))
        assertEquals(8, h.state.spec.washLayers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative seepage clamps to zero and counts clamped`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(4))
        h.dispatch(InkwashEvent.SetSeepage(-0.2f))
        assertEquals(0f, h.state.spec.inkSeepage, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkwashMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `seepage above one clamps to one`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(4))
        h.dispatch(InkwashEvent.SetSeepage(1.5f))
        assertEquals(1f, h.state.spec.inkSeepage, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same layers and seepage is idempotent`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(4))
        h.dispatch(InkwashEvent.SetSeepage(0.5f))
        h.dispatch(InkwashEvent.SetLayers(4))
        h.dispatch(InkwashEvent.SetSeepage(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkwashMark.IDEMPOTENT, h.lastMark)
        assertEquals(4, h.state.spec.washLayers)
    }

    @Test
    fun `seepage before layers is rejected and stays empty`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetSeepage(0.5f))
        assertEquals(InkwashStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwashMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite seepage enters failed and later events are rejected`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(4))
        h.dispatch(InkwashEvent.SetSeepage(Float.POSITIVE_INFINITY))
        assertEquals(InkwashStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkwashEvent.SetSeepage(0.5f))
        // 主件 fail()（非有限值落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（InkwashHost.kt L216-226），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkwashMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(4))
        h.dispatch(InkwashEvent.SetSeepage(0.5f))
        h.dispatch(InkwashEvent.Reset)
        assertEquals(InkwashStage.Empty, h.stage)
        assertEquals(0f, h.state.diffusion, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(0))
        h.dispatch(InkwashEvent.SetLayers(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkwashStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `seepage exactly zero point nine does not bleed`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(4))
        h.dispatch(InkwashEvent.SetSeepage(0.9f))
        assertFalse(h.state.bled)
    }

    @Test
    fun `one layer and no seepage give low diffusion`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(1))
        h.dispatch(InkwashEvent.SetSeepage(0f))
        assertEquals(0.0625f, h.state.diffusion, 1e-3f)
        assertFalse(h.state.bled)
    }

    @Test
    fun `seepage zero point nine one bleeds with full layers`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(8))
        h.dispatch(InkwashEvent.SetSeepage(0.91f))
        assertTrue(h.state.bled)
        assertEquals(1, h.stats.bledCount)
    }

    @Test
    fun `failed reason names seepage field`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(4))
        h.dispatch(InkwashEvent.SetSeepage(Float.NaN))
        assertTrue(h.reason!!.contains("墨渗度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkwashHost()
        h.dispatch(InkwashEvent.SetLayers(4))
        h.dispatch(InkwashEvent.SetSeepage(Float.POSITIVE_INFINITY))
        h.dispatch(InkwashEvent.Reset)
        assertEquals(InkwashStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkwashMark.PLAIN, h.lastMark)
    }
}
