package io.legado.app.core.host.shelfniche

import io.legado.app.core.host.shelfniche.ShelfnicheEvent
import io.legado.app.core.host.shelfniche.ShelfnicheHost
import io.legado.app.core.host.shelfniche.ShelfnicheMark
import io.legado.app.core.host.shelfniche.ShelfnicheStage
import io.legado.app.core.host.shelfniche.ShelfnicheStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 壁龛位状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfnicheHostTest {

    @Test
    fun `fresh host starts empty with zero margin and no jam`() {
        val h = ShelfnicheHost()
        assertEquals(ShelfnicheStage.Empty, h.stage)
        assertEquals(0f, h.state.margin, 1e-4f)
        assertFalse(h.state.jammed)
    }

    @Test
    fun `set depth seeds condition and leaves host non empty`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(300f))
        assertTrue(h.stage != ShelfnicheStage.Empty)
        assertEquals(300f, h.state.spec.nicheDepthMm, 1e-4f)
    }

    @Test
    fun `deepest widest niche reaches full margin without jam`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(500f))
        h.dispatch(ShelfnicheEvent.SetWidth(800f))
        // 500/500×0.5 + 800/800×0.5 = 0.5 + 0.5 = 1.0，不判塞满。
        assertEquals(1f, h.state.margin, 1e-4f)
        assertFalse(h.state.jammed)
        assertEquals(ShelfnicheStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `shallow narrow niche is flagged jammed`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(100f))
        h.dispatch(ShelfnicheEvent.SetWidth(100f))
        // 100/500×0.5 + 100/800×0.5 = 0.1 + 0.0625 = 0.1625 < 0.2 判塞满。
        assertEquals(0.1625f, h.state.margin, 1e-3f)
        assertTrue(h.state.jammed)
        assertEquals(1, h.stats.jammedCount)
        assertEquals(ShelfnicheMark.JAMMED, h.lastMark)
        assertEquals(ShelfnicheStage.Degraded, h.stage)
    }

    @Test
    fun `margin exactly zero point two does not jam`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(100f))
        h.dispatch(ShelfnicheEvent.SetWidth(160f))
        // 100/500×0.5 + 160/800×0.5 = 0.1 + 0.1 = 0.2；闸门严格小于，等号不成立。
        assertEquals(0.2f, h.state.margin, 1e-3f)
        assertFalse(h.state.jammed)
    }

    @Test
    fun `margin just below gate on width side jams`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(100f))
        h.dispatch(ShelfnicheEvent.SetWidth(150f))
        // 0.1 + 150/800×0.5 = 0.1 + 0.09375 = 0.19375 < 0.2。
        assertEquals(0.19375f, h.state.margin, 1e-3f)
        assertTrue(h.state.jammed)
    }

    @Test
    fun `depth below hundred clamps to hundred and counts clamped`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(-10f))
        assertEquals(100f, h.state.spec.nicheDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfnicheMark.CLAMPED, h.lastMark)
        assertEquals(ShelfnicheStage.Degraded, h.stage)
    }

    @Test
    fun `depth above five hundred clamps to five hundred`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(900f))
        assertEquals(500f, h.state.spec.nicheDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width below hundred clamps to hundred`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(500f))
        h.dispatch(ShelfnicheEvent.SetWidth(-50f))
        assertEquals(100f, h.state.spec.nicheWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfnicheMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `width above eight hundred clamps to eight hundred`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(500f))
        h.dispatch(ShelfnicheEvent.SetWidth(1000f))
        assertEquals(800f, h.state.spec.nicheWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same depth and width is idempotent`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(300f))
        h.dispatch(ShelfnicheEvent.SetWidth(400f))
        h.dispatch(ShelfnicheEvent.SetDepth(300f))
        h.dispatch(ShelfnicheEvent.SetWidth(400f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfnicheMark.IDEMPOTENT, h.lastMark)
        // 300/500×0.5 + 400/800×0.5 = 0.3 + 0.25 = 0.55。
        assertEquals(0.55f, h.state.margin, 1e-3f)
    }

    @Test
    fun `width before depth is rejected and stays empty`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetWidth(400f))
        assertEquals(ShelfnicheStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfnicheMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth enters failed and later events are rejected`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(300f))
        h.dispatch(ShelfnicheEvent.SetDepth(Float.NaN))
        assertEquals(ShelfnicheStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfnicheEvent.SetDepth(500f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfnicheMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite depth enters failed`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfnicheStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(500f))
        h.dispatch(ShelfnicheEvent.SetWidth(800f))
        h.dispatch(ShelfnicheEvent.Reset)
        assertEquals(ShelfnicheStage.Empty, h.stage)
        assertEquals(0f, h.state.margin, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(-10f))
        h.dispatch(ShelfnicheEvent.SetDepth(300f))
        assertEquals(ShelfnicheStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfnicheHost()
        h.dispatch(ShelfnicheEvent.SetDepth(-10f))
        h.dispatch(ShelfnicheEvent.SetWidth(400f))
        h.dispatch(ShelfnicheEvent.SetWidth(400f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfnicheStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
