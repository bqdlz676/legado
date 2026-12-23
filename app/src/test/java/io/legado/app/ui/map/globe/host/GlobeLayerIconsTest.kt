package io.legado.app.ui.map.globe.host

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地球仪图层图标映射单测（切片-24 `GLOBE_LAYERS` 落点）。
 *
 * 为什么测这条：大气 / 云层两枚 chip 与其余六层文字 chip 分列槽位，图标错位会把云层环挂到大气上；
 * 断言两枚逐枚对应、其余六层回落 null。纯 JVM，不测像素。
 */
class GlobeLayerIconsTest {

    @Test
    fun atmosphere_maps_to_atmos_icon() {
        assertEquals(InkIconSet.GLOBE_ATMOS, GlobeLayerIcons.iconFor(MapLayer.ATMOSPHERE))
    }

    @Test
    fun cloud_maps_to_cloud_icon() {
        assertEquals(InkIconSet.GLOBE_CLOUD, GlobeLayerIcons.iconFor(MapLayer.CLOUD))
    }

    @Test
    fun other_layers_fallback_to_null() {
        listOf(
            MapLayer.POWER,
            MapLayer.CITY,
            MapLayer.RIVER,
            MapLayer.ROUTE,
            MapLayer.CONTOUR,
            MapLayer.SATELLITE,
        ).forEach { layer ->
            assertNull(GlobeLayerIcons.iconFor(layer))
        }
    }

    @Test
    fun pinned_list_has_two_distinct_icons() {
        assertEquals(2, GlobeLayerIcons.pinned.size)
        assertEquals(2, GlobeLayerIcons.pinned.toSet().size)
        assertTrue(GlobeLayerIcons.pinned.all { it > 0 })
    }

    @Test
    fun `大气云层默认开且登记在开关清单`() {
        val toggles = MapLayerToggles()
        // 大气 / 云层默认开：辉光是球壳与暗底之间的边缘分界基线，云壳薄环不压地表（理由见 MapLayerToggles 类注）。
        assertTrue(toggles.isOn(MapLayer.ATMOSPHERE))
        assertTrue(toggles.isOn(MapLayer.CLOUD))
        assertTrue(toggles.enabled().contains(MapLayer.ATMOSPHERE))
        assertTrue(toggles.enabled().contains(MapLayer.CLOUD))
        assertFalse(toggles.disabled().contains(MapLayer.ATMOSPHERE))
        assertFalse(toggles.disabled().contains(MapLayer.CLOUD))
    }
}
