package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 五行五方锚点表与德行表单测（纯 JVM）。
 * 覆盖 T1（418–425）、T6（459–464）、冲突 15（209–213）；正例 / 边界 / 非法三类齐。
 */
class WuxingTest {

    @Test
    fun `锚点-五方齐全`() {
        assertEquals(5, Wuxing.ANCHORS.size)
    }

    @Test
    fun `锚点-中原坐标三十四零一百一十二零`() {
        val center = Wuxing.anchorOf(Wuxing.Wuxing.TU)
        assertEquals(34.0, center.lat, 0.0)
        assertEquals(112.0, center.lng, 0.0)
    }

    @Test
    fun `锚点-东锚点三十四零一百一十七零`() {
        val east = Wuxing.anchorOf(Wuxing.Wuxing.MU)
        assertEquals(34.0, east.lat, 0.0)
        assertEquals(117.0, east.lng, 0.0)
    }

    @Test
    fun `锚点-西锚点三十四零一百零七零`() {
        val west = Wuxing.anchorOf(Wuxing.Wuxing.JIN)
        assertEquals(34.0, west.lat, 0.0)
        assertEquals(107.0, west.lng, 0.0)
    }

    @Test
    fun `锚点-南锚点三十零一百一十二零`() {
        val south = Wuxing.anchorOf(Wuxing.Wuxing.HUO)
        assertEquals(30.0, south.lat, 0.0)
        assertEquals(112.0, south.lng, 0.0)
    }

    @Test
    fun `锚点-北锚点三十八零一百一十二零`() {
        val north = Wuxing.anchorOf(Wuxing.Wuxing.SHUI)
        assertEquals(38.0, north.lat, 0.0)
        assertEquals(112.0, north.lng, 0.0)
    }

    @Test
    fun `锚点-五点互不重合`() {
        val coords = Wuxing.ANCHORS.map { "${it.lat},${it.lng}" }
        assertEquals(5, coords.toSet().size)
    }

    @Test
    fun `锚点-全部落在中国区示意盒十八至四十五北纬七十三至一百三十五东经`() {
        Wuxing.ANCHORS.forEach {
            assertTrue(it.lat in CosmoParams.CHINA_BOX_MIN_LAT..CosmoParams.CHINA_BOX_MAX_LAT)
            assertTrue(it.lng in CosmoParams.CHINA_BOX_MIN_LNG..CosmoParams.CHINA_BOX_MAX_LNG)
        }
    }

    @Test
    fun `当令-夏至火立秋金冬至水立春木`() {
        assertEquals(Wuxing.Wuxing.HUO, Wuxing.reigningElementAt(90.0))
        assertEquals(Wuxing.Wuxing.JIN, Wuxing.reigningElementAt(135.0))
        assertEquals(Wuxing.Wuxing.SHUI, Wuxing.reigningElementAt(270.0))
        assertEquals(Wuxing.Wuxing.MU, Wuxing.reigningElementAt(315.0))
    }

    @Test
    fun `当令-长夏未月归土`() {
        assertEquals(Wuxing.Wuxing.TU, Wuxing.reigningElementAt(120.0))
    }

    @Test
    fun `德行-五行德行行齐全`() {
        assertEquals(5, Wuxing.ROWS.size)
    }

    @Test
    fun `德行-洪范短语逐字`() {
        val byElement = Wuxing.ROWS.associate { it.element to it.virtue }
        assertEquals("曲直", byElement[Wuxing.Wuxing.MU])
        assertEquals("炎上", byElement[Wuxing.Wuxing.HUO])
        assertEquals("稼穑", byElement[Wuxing.Wuxing.TU])
        assertEquals("从革", byElement[Wuxing.Wuxing.JIN])
        assertEquals("润下", byElement[Wuxing.Wuxing.SHUI])
    }

    @Test
    fun `德行-相生在前相克在后`() {
        Wuxing.ROWS.forEach {
            assertEquals(2, it.shengKe.size)
            assertTrue(it.shengKe[0].contains("生"))
            assertTrue(it.shengKe[1].contains("克"))
        }
    }

    @Test
    fun `边界-零度黄经属木`() {
        assertEquals(Wuxing.Wuxing.MU, Wuxing.reigningElementAt(0.0))
    }

    @Test
    fun `边界-三百五十九度仍属木`() {
        assertEquals(Wuxing.Wuxing.MU, Wuxing.reigningElementAt(359.0))
    }

    @Test
    fun `非法-负黄经归一化后判行`() {
        // -90° ≡ 270°，冬至水位。
        assertEquals(Wuxing.Wuxing.SHUI, Wuxing.reigningElementAt(-90.0))
    }

    @Test
    fun `幂等-同一黄经两次判行相等`() {
        assertEquals(Wuxing.reigningElementAt(165.0), Wuxing.reigningElementAt(165.0))
    }

    @Test
    fun `非法-锚点色名为既有token不造裸色`() {
        Wuxing.ANCHORS.forEach {
            assertFalse(it.colorToken.startsWith("#"))
        }
    }
}
