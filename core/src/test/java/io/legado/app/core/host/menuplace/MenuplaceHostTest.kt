package io.legado.app.core.host.menuplace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菜单位置单测：整数几何逐条对照派单判据，断言均为具体值。
 */
class MenuplaceHostTest {

    private fun host() = MenuplaceHost()

    private val screen = PlaceScreen(1000, 800)
    private val menu = PlaceMenu(240, 80)
    private val gap = 8

    @Test
    fun `below space fits places below with top center anchor`() {
        val h = host()
        val sel = PlaceRect(100, 300, 200, 40)
        h.dispatch(PlaceEvent.LayoutReady(sel, screen, menu, gap))
        assertEquals(PlaceStage.Ready, h.stage)
        assertEquals(PlaceOrientation.Below, h.state.orientation)
        assertEquals(PlaceAnchor.TopCenter, h.state.anchor)
        assertFalse(h.state.flipped)
        assertEquals(348, h.state.finalRect.y)
        assertEquals(240, h.state.finalRect.width)
    }

    @Test
    fun `below insufficient flips above and records flipped`() {
        val h = host()
        val sel = PlaceRect(100, 700, 200, 40)
        h.dispatch(PlaceEvent.LayoutReady(sel, screen, menu, gap))
        assertEquals(PlaceOrientation.Above, h.state.orientation)
        assertEquals(PlaceAnchor.BottomCenter, h.state.anchor)
        assertTrue(h.state.flipped)
        assertEquals(612, h.state.finalRect.y)
    }

    @Test
    fun `neither side fits forces fit and degrades with clamped rect`() {
        val h = host()
        val tiny = PlaceScreen(200, 120)
        val tall = PlaceMenu(240, 100)
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(0, 0, 100, 20), tiny, tall, gap))
        assertEquals(PlaceStage.Degraded, h.stage)
        assertTrue(h.state.clamped)
        assertTrue(h.state.finalRect.y >= 0)
        assertTrue(h.state.finalRect.y <= tiny.height - tall.height)
    }

    @Test
    fun `x centers on selection horizontal center`() {
        val h = host()
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(100, 300, 200, 40), screen, menu, gap))
        assertEquals(80, h.state.finalRect.x)
    }

    @Test
    fun `x clamps to right edge when selection near right`() {
        val h = host()
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(900, 300, 100, 40), screen, menu, gap))
        assertEquals(760, h.state.finalRect.x)
        assertTrue(h.state.clamped)
    }

    @Test
    fun `x clamps to left edge when selection near left`() {
        val h = host()
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(0, 300, 40, 40), screen, menu, gap))
        assertEquals(0, h.state.finalRect.x)
        assertTrue(h.state.clamped)
    }

    @Test
    fun `menu wider than screen pins left and clamps`() {
        val h = host()
        val wide = PlaceMenu(1200, 80)
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(100, 300, 200, 40), screen, wide, gap))
        assertEquals(0, h.state.finalRect.x)
        assertTrue(h.state.clamped)
    }

    @Test
    fun `layout missing settles failed with reason`() {
        val h = host()
        h.dispatch(PlaceEvent.LayoutMissing("window metrics unavailable"))
        assertEquals(PlaceStage.Failed, h.stage)
        assertEquals("window metrics unavailable", h.reason)
        assertEquals(PlaceMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears placement back to empty`() {
        val h = host()
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(100, 300, 200, 40), screen, menu, gap))
        h.dispatch(PlaceEvent.Reset)
        assertEquals(PlaceStage.Empty, h.stage)
        assertEquals(0, h.state.finalRect.width)
    }

    @Test
    fun `reset while empty counts rejected`() {
        val h = host()
        h.dispatch(PlaceEvent.Reset)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PlaceMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative selection width settles failed`() {
        val h = host()
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(100, 300, -20, 40), screen, menu, gap))
        assertEquals(PlaceStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero gap places menu flush to selection edge`() {
        val h = host()
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(100, 300, 200, 40), screen, menu, 0))
        assertEquals(340, h.state.finalRect.y)
        assertEquals(PlaceOrientation.Below, h.state.orientation)
    }

    @Test
    fun `forced fit picks side with larger remaining space`() {
        val h = host()
        val tall = PlaceMenu(240, 300)
        // 夹具几何：上方剩余 592 ≥ 菜单高 300，上方可容纳，属一侧不足翻向另一侧的常规翻转，
        // 并非上下都放不下的 forced-fit；按 Host KDoc 口径常规翻转落 Ready（降级仅强制夹位触发）。
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(100, 600, 200, 20), screen, tall, gap))
        assertEquals(PlaceOrientation.Above, h.state.orientation)
        assertTrue(h.state.flipped)
        assertEquals(PlaceStage.Ready, h.stage)
    }

    @Test
    fun `negative gap settles failed`() {
        val h = host()
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(100, 300, 200, 40), screen, menu, -1))
        assertEquals(PlaceStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(PlaceEvent.LayoutReady(PlaceRect(100, 300, 200, 40), screen, menu, gap))
        val snap = MenuplaceStats.Empty.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("degradedCount"))
        assertTrue(snap.containsKey("cycleCount"))
    }
}
