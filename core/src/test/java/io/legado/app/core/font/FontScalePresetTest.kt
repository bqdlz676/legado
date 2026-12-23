package io.legado.app.core.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * READ-FONT-01 字号七档+特大预设内核测试。
 * 断言：八档（七档+特大）离散预设；旧 8..16 就近落档；倍率夹取；跨设备冲突判定；锚点/截断常量在位。
 * 纯 JVM，不依赖 Android 类。
 */
class FontScalePresetTest {

    @Test
    fun `presets are seven levels plus extra large`() {
        // 七档 + 特大 = 8 档。
        assertEquals(8, FontScalePreset.PRESETS.size)
        assertEquals(0.80f, FontScalePreset.PRESETS.first().multiplier, 0.001f)
        assertEquals(1.60f, FontScalePreset.PRESETS.last().multiplier, 0.001f)
        assertEquals("特大", FontScalePreset.PRESETS.last().label)
    }

    @Test
    fun `legacy 8 to 16 maps to nearest preset`() {
        assertEquals(0, FontScalePreset.indexFromLegacy(8))
        assertEquals(2, FontScalePreset.indexFromLegacy(10))
        assertEquals(7, FontScalePreset.indexFromLegacy(16))
        // 越界旧值先夹取再落档。
        assertEquals(0, FontScalePreset.indexFromLegacy(1))
        assertEquals(7, FontScalePreset.indexFromLegacy(99))
    }

    @Test
    fun `multiplier clamps to range`() {
        val low = FontScalePreset.nearestIndex(0.2f)
        val high = FontScalePreset.nearestIndex(3.0f)
        assertEquals(0, low)
        assertEquals(7, high)
    }

    @Test
    fun `conflict detected beyond tolerance`() {
        assertTrue(FontScalePreset.conflictBetween(1.4f, 1.0f))
        assertFalse(FontScalePreset.conflictBetween(1.0f, 1.01f, tolerance = 0.02f))
    }

    @Test
    fun `anchor lock and overflow rule constants present`() {
        assertEquals("lock-current-anchor", FontScalePreset.ANCHOR_LOCK)
        assertEquals("ellipsis-end", FontScalePreset.OVERFLOW_RULE)
        assertTrue(FontScalePreset.CONFLICT_HINT.isNotBlank())
    }

    @Test
    fun `out of range index falls back to standard`() {
        assertEquals(2, FontScalePreset.presetAt(-1).index)
        assertEquals(2, FontScalePreset.presetAt(99).index)
    }
}
