package io.legado.app.ui.map.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D17 壳目录纯判定单测：地域可选视图、默认图层、图层适用范围、朝代 / 时段目录长度。
 * 纯 JVM，不依赖 Compose / Android 运行时。
 */
class MapShellCatalogTest {

    @Test
    fun `china region offers 2d and sandbox only`() {
        assertEquals(
            listOf(MapViewMode.MAP_2D, MapViewMode.SANDBOX_3D),
            MapShellCatalog.allowedViews(MapRegion.CHINA),
        )
    }

    @Test
    fun `world region offers 2d and globe only`() {
        assertEquals(
            listOf(MapViewMode.MAP_2D, MapViewMode.GLOBE_3D),
            MapShellCatalog.allowedViews(MapRegion.WORLD),
        )
    }

    @Test
    fun `china default layers are boundary city river`() {
        assertEquals(
            setOf(MapLayer.BOUNDARY, MapLayer.CITY, MapLayer.RIVER),
            MapShellCatalog.defaultLayers(MapRegion.CHINA),
        )
    }

    @Test
    fun `world default layers are power and place labels`() {
        assertEquals(
            setOf(MapLayer.POWER, MapLayer.PLACE_LABEL),
            MapShellCatalog.defaultLayers(MapRegion.WORLD),
        )
    }

    @Test
    fun `china dynasty catalog has 18 entries`() {
        assertEquals(18, MapShellCatalog.CHINA_DYNASTIES.size)
        assertEquals("西周", MapShellCatalog.CHINA_DYNASTIES.first())
        assertEquals("清", MapShellCatalog.CHINA_DYNASTIES.last())
    }

    @Test
    fun `world period catalog has 5 entries`() {
        assertEquals(
            listOf("古典", "中世纪", "近代", "二战", "现代"),
            MapShellCatalog.WORLD_PERIODS,
        )
    }

    @Test
    fun `eras follow region`() {
        assertEquals(MapShellCatalog.CHINA_DYNASTIES, MapShellCatalog.eras(MapRegion.CHINA))
        assertEquals(MapShellCatalog.WORLD_PERIODS, MapShellCatalog.eras(MapRegion.WORLD))
    }

    @Test
    fun `shared layers apply to both regions`() {
        assertTrue(MapShellCatalog.isApplicable(MapLayer.SATELLITE, MapRegion.CHINA))
        assertTrue(MapShellCatalog.isApplicable(MapLayer.SATELLITE, MapRegion.WORLD))
        assertTrue(MapShellCatalog.isApplicable(MapLayer.PLACE_LABEL, MapRegion.CHINA))
        assertTrue(MapShellCatalog.isApplicable(MapLayer.PLACE_LABEL, MapRegion.WORLD))
    }

    @Test
    fun `china only layers are hidden in world`() {
        assertFalse(MapShellCatalog.isApplicable(MapLayer.RIVER, MapRegion.WORLD))
        assertFalse(MapShellCatalog.isApplicable(MapLayer.LAKE, MapRegion.WORLD))
        assertTrue(MapShellCatalog.isApplicable(MapLayer.RIVER, MapRegion.CHINA))
    }

    @Test
    fun `power layer is world only`() {
        assertTrue(MapShellCatalog.isApplicable(MapLayer.POWER, MapRegion.WORLD))
        assertFalse(MapShellCatalog.isApplicable(MapLayer.POWER, MapRegion.CHINA))
    }
}
