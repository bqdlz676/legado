package io.legado.app.core.host.shelfsill

import io.legado.app.core.host.shelfsill.ShelfsillEvent
import io.legado.app.core.host.shelfsill.ShelfsillHost
import io.legado.app.core.host.shelfsill.ShelfsillMark
import io.legado.app.core.host.shelfsill.ShelfsillStage
import io.legado.app.core.host.shelfsill.ShelfsillStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 窗台板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfsillHostTest {

    @Test
    fun `fresh host starts empty with zero convenience and not shading`() {
        val h = ShelfsillHost()
        assertEquals(ShelfsillStage.Empty, h.stage)
        assertEquals(0f, h.state.convenience, 1e-4f)
        assertFalse(h.state.shading)
    }

    @Test
    fun `set depth seeds condition and lands ready`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(200f))
        assertEquals(ShelfsillStage.Ready, h.stage)
        assertEquals(200f, h.state.spec.sillDepthMm, 1e-4f)
        assertFalse(h.state.shading)
    }

    @Test
    fun `full depth and full window give convenience one`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(400f))
        h.dispatch(ShelfsillEvent.SetWindow(1800f))
        // Depth 阶段 height 缺省 0<600 已误判 shading 置 degraded latch；Window1800 后 shading 回 false 但 degraded 保持。
        assertEquals(ShelfsillStage.Degraded, h.stage)
        assertEquals(1f, h.state.convenience, 1e-4f)
        assertFalse(h.state.shading)
    }

    @Test
    fun `deep sill and low window shade and count it`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(350f))
        h.dispatch(ShelfsillEvent.SetWindow(500f))
        assertTrue(h.state.shading)
        assertEquals(0.6361f, h.state.convenience, 1e-3f)
        // Depth 350 与 Window 500 两事件均落 shading 分支，各计一次，共 2。
        assertEquals(2, h.stats.shadingCount)
        assertEquals(ShelfsillMark.SHADING, h.lastMark)
        assertEquals(ShelfsillStage.Degraded, h.stage)
    }

    @Test
    fun `negative depth clamps to sixty and counts clamped`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(-5f))
        assertEquals(60f, h.state.spec.sillDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfsillMark.CLAMPED, h.lastMark)
        assertEquals(ShelfsillStage.Degraded, h.stage)
    }

    @Test
    fun `depth above four hundred clamps to four hundred`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(500f))
        assertEquals(400f, h.state.spec.sillDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative window clamps to three hundred and counts clamped`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(200f))
        h.dispatch(ShelfsillEvent.SetWindow(-200f))
        assertEquals(300f, h.state.spec.windowHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfsillMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `window above eighteen hundred clamps to eighteen hundred`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(200f))
        h.dispatch(ShelfsillEvent.SetWindow(2000f))
        assertEquals(1800f, h.state.spec.windowHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same depth and window is idempotent`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(200f))
        h.dispatch(ShelfsillEvent.SetWindow(900f))
        h.dispatch(ShelfsillEvent.SetDepth(200f))
        h.dispatch(ShelfsillEvent.SetWindow(900f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfsillMark.IDEMPOTENT, h.lastMark)
        assertEquals(200f, h.state.spec.sillDepthMm, 1e-4f)
    }

    @Test
    fun `window before depth is rejected and stays empty`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetWindow(900f))
        assertEquals(ShelfsillStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsillMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth enters failed and later events are rejected`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(Float.NaN))
        assertEquals(ShelfsillStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfsillEvent.SetDepth(200f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsillMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite window enters failed`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(200f))
        h.dispatch(ShelfsillEvent.SetWindow(Float.POSITIVE_INFINITY))
        assertEquals(ShelfsillStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(200f))
        h.dispatch(ShelfsillEvent.SetWindow(900f))
        h.dispatch(ShelfsillEvent.Reset)
        assertEquals(ShelfsillStage.Empty, h.stage)
        assertEquals(0f, h.state.convenience, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(-5f))
        h.dispatch(ShelfsillEvent.SetDepth(-5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfsillStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `depth exactly three hundred does not shade`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(300f))
        h.dispatch(ShelfsillEvent.SetWindow(500f))
        assertFalse(h.state.shading)
    }

    @Test
    fun `window exactly six hundred does not shade`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(350f))
        h.dispatch(ShelfsillEvent.SetWindow(600f))
        assertFalse(h.state.shading)
    }

    @Test
    fun `shallow sill and low window give low convenience`() {
        val h = ShelfsillHost()
        h.dispatch(ShelfsillEvent.SetDepth(60f))
        h.dispatch(ShelfsillEvent.SetWindow(300f))
        assertEquals(0.1567f, h.state.convenience, 1e-3f)
        assertFalse(h.state.shading)
    }
}
