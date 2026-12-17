package io.legado.app.ui.map.globe.astro

import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.geo.Geo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

/**
 * 切片-19 昼夜 / 晨昏线纯数学单测：暗半球 ×0.15 偏蓝、晨昏线 5° 渐变带。
 */
class DayNightLightingTest {

    private val bandCos: Double = cos(GlobeConfig.TERMINATOR_BAND_DEG * Geo.DEG2RAD)

    @Test
    fun `晨昏带外全昼全夜`() {
        assertEquals(1f, DayNightLighting.terminatorBlend(1.0), 1e-6f)
        assertEquals(0f, DayNightLighting.terminatorBlend(-1.0), 1e-6f)
        // 带边界：±cos5° 正好落在全昼 / 全夜侧。
        assertEquals(1f, DayNightLighting.terminatorBlend(bandCos), 1e-6f)
        assertEquals(0f, DayNightLighting.terminatorBlend(-bandCos), 1e-6f)
    }

    @Test
    fun `晨昏带中线余弦零处线性过渡到零点五`() {
        assertEquals(0.5f, DayNightLighting.terminatorBlend(0.0), 1e-6f)
        // 带内任一点落在 0..1，不出现硬切超界。
        assertTrue(DayNightLighting.terminatorBlend(0.3) in 0f..1f)
        assertTrue(DayNightLighting.terminatorBlend(-0.3) in 0f..1f)
    }

    @Test
    fun `夜侧亮度压到零点一五昼侧为一`() {
        assertEquals(GlobeConfig.NIGHT_BRIGHTNESS.toDouble(), DayNightLighting.nightDimFactor(-1.0).toDouble(), 1e-6)
        assertEquals(1.0, DayNightLighting.nightDimFactor(1.0).toDouble(), 1e-6)
        // 带内亮度介于 0.15 与 1 之间。
        val mid = DayNightLighting.nightDimFactor(0.0)
        assertTrue(mid >= GlobeConfig.NIGHT_BRIGHTNESS && mid <= 1f)
    }

    @Test
    fun `夜侧冷蓝偏移 R 小于 G 小于 B 昼侧全一`() {
        val day = DayNightLighting.nightTint(1.0)
        assertEquals(1f, day.first, 1e-6f)
        assertEquals(1f, day.second, 1e-6f)
        assertEquals(1f, day.third, 1e-6f)

        val night = DayNightLighting.nightTint(-1.0)
        assertTrue(night.first < night.second)
        assertTrue(night.second < night.third)
        assertTrue(night.first in 0f..1f)
        assertTrue(night.third in 0f..1f)
    }
}
