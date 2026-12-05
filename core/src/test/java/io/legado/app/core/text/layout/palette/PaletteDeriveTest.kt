package io.legado.app.core.text.layout.palette

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * [PaletteDerive] 两档纸底明暗、色相避让与低饱和中性回落单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：LIGHT/DARK 纸底明度相反；点缀色相绕开原色 ±避让宽；
 * 饱和度低于阈值退回中性灰系标 neutral。每条用例标注改坏哪条规则会让它红。
 */
class PaletteDeriveTest {

    private companion object {
        /** HSL 明度经 8-bit RGB 回读存在量化误差，按一个通道步长放宽比对。 */
        const val QUANT_LIGHTNESS_EPS: Double = 1.0 / 255.0
    }

    /** 取两色相在色环上的最短夹角（度）。 */
    private fun hueDistance(a: Double, b: Double): Double {
        val delta = abs(a - b) % 360.0
        return if (delta > 180.0) 360.0 - delta else delta
    }

    /** ⑦LIGHT/DARK 两档纸底明暗相反：亮档纸底明度高于暗档纸底。 */
    @Test
    fun `两档纸底明暗相反`() {
        val base = Argb.pack(255, 200, 40, 40)
        val light = PaletteDerive.derive(base, PaletteDerive.Style.LIGHT)
        val dark = PaletteDerive.derive(base, PaletteDerive.Style.DARK)
        assertTrue(Argb.lightnessOf(light.paper) > Argb.lightnessOf(dark.paper))
        assertTrue(abs(Argb.lightnessOf(light.paper) - 0.94) < QUANT_LIGHTNESS_EPS)
        assertTrue(abs(Argb.lightnessOf(dark.paper) - 0.10) < QUANT_LIGHTNESS_EPS)
    }

    /** ⑧派生态相绕开原色相区间：点缀取互补色相，与原色最短夹角大于避让宽。 */
    @Test
    fun `点缀色相绕开原色避让区间`() {
        val base = Argb.pack(255, 200, 40, 40)
        val gap = PaletteDerive.DEFAULT_HUE_GAP_DEG
        val derived = PaletteDerive.derive(base, PaletteDerive.Style.LIGHT, hueGapDeg = gap)
        val baseHue = Argb.hueOf(base)
        val accentHue = Argb.hueOf(derived.accent)
        assertTrue(hueDistance(baseHue, accentHue) > gap)
    }

    /** ⑨低饱和退回中性灰标 neutral：灰度原色弃用色相，四色走暖灰轴。 */
    @Test
    fun `低饱和原色退回中性灰并标 neutral`() {
        val gray = Argb.pack(255, 128, 128, 128)
        val derived = PaletteDerive.derive(gray, PaletteDerive.Style.LIGHT)
        assertTrue(derived.neutral)
        assertTrue(Argb.saturationOf(derived.accent) < 0.2)
    }

    /** 两档墨色与本档纸底明度相反：亮档墨深、暗档墨浅，保证纸面可读方向。 */
    @Test
    fun `墨色与本档纸底明暗相反`() {
        val base = Argb.pack(255, 200, 40, 40)
        val light = PaletteDerive.derive(base, PaletteDerive.Style.LIGHT)
        val dark = PaletteDerive.derive(base, PaletteDerive.Style.DARK)
        assertTrue(Argb.lightnessOf(light.ink) < Argb.lightnessOf(light.paper))
        assertTrue(Argb.lightnessOf(dark.ink) > Argb.lightnessOf(dark.paper))
    }
}
