package io.legado.app.ui.map.lod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-LOD-01 单测：四级图层显隐表、标签密度收紧、星空无地面层、兜底全量但限 1 atlas。纯 JVM。
 */
class MapLodTableTest {

    @Test
    fun `长安近景图层最全含次标签`() {
        val layers = MapLodTable.visibleLayers(MapTier.CHANGAN)
        assertTrue(layers.containsAll(MapLayer.entries))
        assertTrue(MapLodTable.minorLabelsVisible(MapTier.CHANGAN))
        assertEquals(LabelDensity.ALL, MapLodTable.labelDensity(MapTier.CHANGAN))
    }

    @Test
    fun `中国中景收起次标签`() {
        assertFalse(MapLodTable.minorLabelsVisible(MapTier.CHINA))
        assertTrue(MapLodTable.layerVisible(MapLayer.BOUNDARY, MapTier.CHINA))
        assertTrue(MapLodTable.layerVisible(MapLayer.PASS, MapTier.CHINA))
    }

    @Test
    fun `地球远景只留都城主名河道`() {
        assertFalse(MapLodTable.layerVisible(MapLayer.COUNTY, MapTier.GLOBE))
        assertFalse(MapLodTable.layerVisible(MapLayer.PASS, MapTier.GLOBE))
        assertTrue(MapLodTable.layerVisible(MapLayer.CAPITAL, MapTier.GLOBE))
    }

    @Test
    fun `星空层无地面疆域图层`() {
        val layers = MapLodTable.visibleLayers(MapTier.SKY)
        assertEquals(setOf(MapLayer.MARKER), layers)
        assertEquals(LabelDensity.NONE, MapLodTable.labelDensity(MapTier.SKY))
    }

    @Test
    fun `兜底全量显示但 atlas 限一张`() {
        assertEquals(MapLayer.entries.toSet(), MapLodTable.fallbackAllVisible())
        assertEquals(1, MapLodTable.ATLAS_LIMIT)
    }
}
