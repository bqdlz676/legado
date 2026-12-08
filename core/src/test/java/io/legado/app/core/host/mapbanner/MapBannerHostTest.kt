package io.legado.app.core.host.mapbanner

import io.legado.app.core.host.mapbanner.Banner
import io.legado.app.core.host.mapbanner.BannerMark
import io.legado.app.core.host.mapbanner.BannerStage
import io.legado.app.core.host.mapbanner.MapBannerEvent
import io.legado.app.core.host.mapbanner.MapBannerHost
import io.legado.app.core.host.mapbanner.MapBannerStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地图旗标状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MapBannerHostTest {

    private fun bannerA(): Banner = Banner(id = "a", title = "隘口", x = 0.2f, y = 0.2f, priority = 3)

    private fun bannerB(): Banner = Banner(id = "b", title = "渡口", x = 0.4f, y = 0.4f, priority = 1)

    @Test
    fun `fresh host starts empty with default zoom`() {
        val h = MapBannerHost()
        assertEquals(BannerStage.Empty, h.stage)
        assertEquals(1.0f, h.state.zoom, 1e-4f)
        assertTrue(h.state.banners.isEmpty())
    }

    @Test
    fun `data ready lands ready and keeps every banner visible`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerA(), bannerB())))
        assertEquals(BannerStage.Ready, h.stage)
        assertEquals(2, h.state.banners.size)
        assertEquals(2, h.state.visible.size)
    }

    @Test
    fun `low zoom filters low priority banners and counts filtered`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerA(), bannerB())))
        h.dispatch(MapBannerEvent.SetZoom(0.5f))
        assertEquals(1, h.stats.filteredCount)
        assertEquals(listOf("a"), h.state.visible)
    }

    @Test
    fun `zoom out of range is clamped both sides`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.SetZoom(0.1f))
        assertEquals(0.3f, h.state.zoom, 1e-4f)
        h.dispatch(MapBannerEvent.SetZoom(5.0f))
        assertEquals(4.0f, h.state.zoom, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        // banners 为空时 Empty 优先于 degraded（MapBannerHost.kt refreshStage：banners.isEmpty() 首支），仅 zoom 钳制无旗标仍落 Empty。
        assertEquals(BannerStage.Empty, h.stage)
    }

    @Test
    fun `banner coordinates out of range are clamped`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(Banner(id = "c", title = "营帐", x = 1.7f, y = -0.4f, priority = 2))))
        val saved = h.state.banners.first()
        assertEquals(1f, saved.x, 1e-4f)
        assertEquals(0f, saved.y, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `focus existing banner keeps only it in visible`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerA(), bannerB())))
        h.dispatch(MapBannerEvent.Focus("b"))
        assertEquals("b", h.focusId)
        assertEquals(listOf("b"), h.state.visible)
    }

    @Test
    fun `focus missing id is rejected without touching visible`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerA())))
        h.dispatch(MapBannerEvent.Focus("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BannerMark.REJECTED, h.lastMark)
        assertEquals(listOf("a"), h.state.visible)
    }

    @Test
    fun `data ready with repeated id overwrites previous entry`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerA())))
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerA())))
        assertEquals(1, h.stats.overwriteCount)
        assertEquals(BannerMark.OVERWRITE, h.lastMark)
    }

    @Test
    fun `focus is cleared when focused banner disappears`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerA(), bannerB())))
        h.dispatch(MapBannerEvent.Focus("a"))
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerB())))
        assertNull(h.focusId)
        assertEquals(listOf("b"), h.state.visible)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerA(), bannerB())))
        h.dispatch(MapBannerEvent.Focus("a"))
        h.dispatch(MapBannerEvent.Reset)
        assertEquals(BannerStage.Empty, h.stage)
        assertTrue(h.state.banners.isEmpty())
        assertTrue(h.state.visible.isEmpty())
        assertNull(h.focusId)
    }

    @Test
    fun `non finite coordinate enters failed with reason`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(Banner(id = "d", title = "水寨", x = Float.NaN, y = 0.3f, priority = 2))))
        assertEquals(BannerStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerA(), bannerB())))
        h.dispatch(MapBannerEvent.SetZoom(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["filteredCount"])
        val emptySnap = MapBannerStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `high zoom keeps low priority banner visible`() {
        val h = MapBannerHost()
        h.dispatch(MapBannerEvent.DataReady(listOf(bannerA(), bannerB())))
        h.dispatch(MapBannerEvent.SetZoom(1.5f))
        assertEquals(2, h.state.visible.size)
    }
}
