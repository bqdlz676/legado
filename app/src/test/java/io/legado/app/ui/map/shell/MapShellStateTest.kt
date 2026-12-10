package io.legado.app.ui.map.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D17 壳状态流转纯函数单测：地域 / 视图切换回落、图层过滤与翻折、滑条夹紧、
 * 现代基线与古湖泊联动。不依赖 Compose / Android。
 */
class MapShellStateTest {

    @Test
    fun `initial china state carries china defaults`() {
        val state = MapShellState.initial(MapRegion.CHINA)
        assertEquals(MapRegion.CHINA, state.region)
        assertEquals(MapViewMode.MAP_2D, state.view)
        assertEquals(MapShellCatalog.MODERN_BASELINE, state.eraIndex)
        assertEquals(
            setOf(MapLayer.BOUNDARY, MapLayer.CITY, MapLayer.RIVER),
            state.layers,
        )
        assertNull(state.eraLabel)
    }

    @Test
    fun `switching sandbox to world falls back to 2d`() {
        val china = MapShellState.initial(MapRegion.CHINA).copy(view = MapViewMode.SANDBOX_3D)
        val world = switchRegion(china, MapRegion.WORLD)
        assertEquals(MapRegion.WORLD, world.region)
        assertEquals(MapViewMode.MAP_2D, world.view)
    }

    @Test
    fun `switching globe to china falls back to 2d`() {
        val world = MapShellState.initial(MapRegion.WORLD).copy(view = MapViewMode.GLOBE_3D)
        val china = switchRegion(world, MapRegion.CHINA)
        assertEquals(MapViewMode.MAP_2D, china.view)
    }

    @Test
    fun `region switch drops china-only layers and falls back to world defaults`() {
        val china = MapShellState.initial(MapRegion.CHINA)
        val world = switchRegion(china, MapRegion.WORLD)
        assertFalse(MapLayer.RIVER in world.layers)
        assertEquals(
            setOf(MapLayer.POWER, MapLayer.PLACE_LABEL),
            world.layers,
        )
    }

    @Test
    fun `region switch keeps shared layers`() {
        val china = MapShellState.initial(MapRegion.CHINA)
            .copy(layers = MapShellCatalog.defaultLayers(MapRegion.CHINA) + MapLayer.SATELLITE)
        val world = switchRegion(china, MapRegion.WORLD)
        assertTrue(MapLayer.SATELLITE in world.layers)
    }

    @Test
    fun `switch view applies when allowed`() {
        val china = MapShellState.initial(MapRegion.CHINA)
        val next = switchView(china, MapViewMode.SANDBOX_3D)
        assertEquals(MapViewMode.SANDBOX_3D, next.view)
    }

    @Test
    fun `switch view rejected when not allowed keeps current`() {
        val china = MapShellState.initial(MapRegion.CHINA)
        val next = switchView(china, MapViewMode.GLOBE_3D)
        assertEquals(MapViewMode.MAP_2D, next.view)
    }

    @Test
    fun `era index clamps into current catalog`() {
        val china = MapShellState.initial(MapRegion.CHINA)
        assertEquals(17, setEra(china, 99).eraIndex)
        assertEquals(0, setEra(china, -9).eraIndex)
        assertEquals(MapShellCatalog.MODERN_BASELINE, setEra(china, MapShellCatalog.MODERN_BASELINE).eraIndex)
    }

    @Test
    fun `reset to modern clears era selection`() {
        val state = setEra(MapShellState.initial(MapRegion.CHINA), 11)
        assertEquals("唐", state.eraLabel)
        val modern = resetToModern(state)
        assertEquals(MapShellCatalog.MODERN_BASELINE, modern.eraIndex)
        assertNull(modern.eraLabel)
    }

    @Test
    fun `toggle layer flips membership when applicable`() {
        val china = MapShellState.initial(MapRegion.CHINA)
        val withLake = toggleLayer(china, MapLayer.LAKE)
        assertTrue(MapLayer.LAKE in withLake.layers)
        val withoutLake = toggleLayer(withLake, MapLayer.LAKE)
        assertFalse(MapLayer.LAKE in withoutLake.layers)
    }

    @Test
    fun `toggle world only layer ignored in china`() {
        val china = MapShellState.initial(MapRegion.CHINA)
        val next = toggleLayer(china, MapLayer.POWER)
        assertFalse(MapLayer.POWER in next.layers)
    }

    @Test
    fun `lake layer hidden at modern baseline even if toggled`() {
        val china = toggleLayer(MapShellState.initial(MapRegion.CHINA), MapLayer.LAKE)
        assertFalse(china.isLayerActive(MapLayer.LAKE))
    }

    @Test
    fun `lake layer active under historical era`() {
        val china = setEra(toggleLayer(MapShellState.initial(MapRegion.CHINA), MapLayer.LAKE), 2)
        assertTrue(china.isLayerActive(MapLayer.LAKE))
    }

    @Test
    fun `layer not active when toggled off`() {
        val china = MapShellState.initial(MapRegion.CHINA)
        assertFalse(china.isLayerActive(MapLayer.LAKE))
        assertTrue(china.isLayerActive(MapLayer.RIVER))
    }
}
