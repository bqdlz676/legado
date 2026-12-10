package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本层尺寸 / 间距 / 字号 / 几何常量单测（纯 JVM）。
 * 覆盖 §4.2（279–291）、T1 第 5 条中国区盒；正例 / 边界 / 非法三类齐。
 */
class CosmoParamsTest {

    @Test
    fun `热区-下限四十八dp`() {
        assertEquals(48f, CosmoParams.HIT_ZONE_SIDE_DP, 0f)
    }

    @Test
    fun `字号-卦名与正文十四sp`() {
        assertEquals(14f, CosmoParams.GUA_LABEL_FONT_SP, 0f)
        assertEquals(14f, CosmoParams.PANEL_BODY_FONT_SP, 0f)
    }

    @Test
    fun `字号-月令卡标题十六sp`() {
        assertEquals(16f, CosmoParams.PANEL_TITLE_FONT_SP, 0f)
    }

    @Test
    fun `圆角-月令卡复用二十dp`() {
        assertEquals(20f, CosmoParams.CARD_RADIUS_DP, 0f)
    }

    @Test
    fun `间距-列表与标签间距八dp`() {
        assertEquals(8f, CosmoParams.LIST_SPACING_DP, 0f)
        assertEquals(8f, CosmoParams.LABEL_GAP_DP, 0f)
    }

    @Test
    fun `节气盘-盘径不小于九十六dp`() {
        assertTrue(CosmoParams.PANEL_MIN_DIAMETER_DP >= 96f)
    }

    @Test
    fun `动效-悬停一点三倍`() {
        assertEquals(1.3f, CosmoParams.HOVER_SCALE, 0f)
    }

    @Test
    fun `动效-按下一点六倍`() {
        assertEquals(1.6f, CosmoParams.PRESS_SCALE, 0f)
    }

    @Test
    fun `禁用态-透明度零点三零`() {
        assertEquals(0.30f, CosmoParams.DISABLED_OPACITY, 0f)
    }

    @Test
    fun `中国盒-纬度十八至四十五经度七十三至一百三十五`() {
        assertEquals(18.0, CosmoParams.CHINA_BOX_MIN_LAT, 0.0)
        assertEquals(45.0, CosmoParams.CHINA_BOX_MAX_LAT, 0.0)
        assertEquals(73.0, CosmoParams.CHINA_BOX_MIN_LNG, 0.0)
        assertEquals(135.0, CosmoParams.CHINA_BOX_MAX_LNG, 0.0)
    }

    @Test
    fun `倾角-视觉二十三点五历算二十三点四四`() {
        assertEquals(23.5, CosmoParams.AXIAL_TILT_VISUAL_DEG, 0.0)
        assertEquals(23.44, CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG, 0.0)
    }

    @Test
    fun `定气-黄经步长十五度`() {
        assertEquals(15.0, CosmoParams.SOLAR_LONGITUDE_SPACING_DEG, 0.0)
    }

    @Test
    fun `时区-默认北京时间UTC加八`() {
        assertEquals(8, CosmoParams.DEFAULT_ZONE_OFFSET_HOURS)
    }

    @Test
    fun `物候线-线宽二dp透明度零点二零`() {
        assertEquals(2f, CosmoParams.HOU_LINE_WIDTH_DP, 0f)
        assertEquals(0.20f, CosmoParams.HOU_LINE_ALPHA, 0f)
    }

    @Test
    fun `边界-尺寸间距字号常量非负`() {
        assertTrue(CosmoParams.SUBSOLAR_DOT_DIAMETER_DP >= 0f)
        assertTrue(CosmoParams.ANCHOR_DOT_DIAMETER_DP >= 0f)
        assertTrue(CosmoParams.TROPIC_LINE_WIDTH_DP >= 0f)
        assertTrue(CosmoParams.ANCHOR_ALPHA_DORMANT in 0f..1f)
        assertTrue(CosmoParams.SNOW_WHITE_ALPHA in 0f..1f)
    }
}
