package io.legado.app.ui.book.read.ink

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ReaderColorPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * 落文 · 夜纸派生单测（阅读层夜色纸）。
 *
 * 口径：夜纸不是一个手挑的 hex，而是由日纸纸底/墨色按「同色相、压明度、按 WCAG 反解对比度」算出来的。
 * 所以这里测的是算式性质（确定性、明度上限、对比度下限、颗粒更弱），不是某一串具体颜色。
 */
class NightPaperTest {

    private val dayPaper = 0xFFF7F1E6L
    private val dayInk = 0xFF1A1410L
    private val vermillion = 0xFFC23B2EL

    @Test
    fun derive_is_deterministic() {
        assertEquals(
            NightPaper.derive(dayPaper, dayInk, vermillion),
            NightPaper.derive(dayPaper, dayInk, vermillion),
        )
    }

    @Test
    fun night_paper_is_near_black_but_opaque() {
        val p = NightPaper.derive(dayPaper, dayInk, vermillion)
        // 明度压到 0.07 附近：相对亮度必然很低，但不是纯黑（保一点纸的呼吸）。
        val lum = luminance(p.paper)
        assertTrue("night paper 相对亮度应 < 0.02，实际 $lum", lum < 0.02)
        assertTrue("night paper 不应是纯黑", lum > 0.0)
        assertEquals("alpha 必须不透明", 0xFFL, (p.paper ushr 24) and 0xFF)
    }

    @Test
    fun ink_against_night_paper_reaches_seven_to_one() {
        val p = NightPaper.derive(dayPaper, dayInk, vermillion)
        val ratio = contrast(p.ink, p.paper)
        assertTrue("正文墨对夜纸应 ≥ 7:1，实际 $ratio", ratio >= 7.0)
    }

    @Test
    fun secondary_and_accent_keep_their_targets() {
        val p = NightPaper.derive(dayPaper, dayInk, vermillion)
        assertTrue("次要文字 ≥ 4.5:1", contrast(p.secondary, p.paper) >= 4.5)
        assertTrue("强调色 ≥ 3:1", contrast(p.accent, p.paper) >= 3.0)
        assertNotEquals("强调色不应等于正文墨", p.ink, p.accent)
    }

    @Test
    fun grain_is_weaker_at_night() {
        val p = NightPaper.derive(dayPaper, dayInk)
        assertEquals(NightPaper.NIGHT_GRAIN_ALPHA, p.grainAlpha, 0.0001f)
        // 夜里颗粒更显脏，所以夜纸颗粒必须比日纸 0.05 弱。
        assertTrue(p.grainAlpha < 0.05f)
    }

    @Test
    fun missing_accent_hint_falls_back_to_default_not_zero() {
        val p = NightPaper.derive(dayPaper, dayInk)
        assertNotEquals("accentHint=0 时应回落默认朱砂，不是 0", 0L, p.accent)
    }

    // ── 接入点对账：夜档预设由同一 derive 入参产出，两套注册表逐值一致 ──

    @Test
    fun `wired night preset matches derive from day source tokens`() {
        // 接入点入参就是日纸真源（组件层主 token：纸底 / 正文墨 / 暖金）。
        val derived = NightPaper.derive(
            dayPaper = ComponentPalette.BG_PAGE,
            dayInk = ComponentPalette.TEXT_PRIMARY,
            accentHint = ComponentPalette.BRAND_GOLD,
        )
        val x63 = D20ThemePresets.NIGHT_INK_BLACK
        val x81 = ReaderColorPresets.NIGHT_INK_BLACK

        // X63 预设注册表：纸 / 墨 / 金 / 次阶与 derive 输出逐值相等。
        assertEquals(derived.paper, x63.paper)
        assertEquals(derived.ink, x63.ink)
        assertEquals(derived.accent, x63.gold)
        assertEquals(derived.secondary, x63.muted)

        // X81 组件层 token：同一套派生值，无第二份手挑夜色。
        assertEquals(derived.paper, x81.paper)
        assertEquals(derived.ink, x81.ink)
        assertEquals(derived.accent, x81.gold)
        assertEquals(derived.secondary, x81.muted)

        // 高亮带 DARK 混色基准与旧壳 DARK 档也转发 derive：夜纸/夜墨四处入口同一真源。
        assertEquals(derived.paper, ComponentPalette.BG_PAGE_DARK)
        assertEquals(derived.ink, ComponentPalette.TEXT_PRIMARY_DARK)
        assertEquals(derived.paper, ReaderTheme.DARK.backgroundArgb)
        assertEquals(derived.ink, ReaderTheme.DARK.foregroundArgb)

        // 两套注册表夜档不得分叉：壳背景 / 引擎自绘 / 文字面同一套夜色。
        assertEquals(x63.paper, x81.paper)
        assertEquals(x63.ink, x81.ink)
        assertEquals(x63.gold, x81.gold)
        assertEquals(x63.muted, x81.muted)
        // 派生金饰对夜纸已达 ≥3:1，不需要独立浅金变体。
        assertNull(x81.goldLight)
    }

    @Test
    fun `wired night paper and ink keep day hue`() {
        val derived = NightPaper.derive(
            dayPaper = ComponentPalette.BG_PAGE,
            dayInk = ComponentPalette.TEXT_PRIMARY,
            accentHint = ComponentPalette.BRAND_GOLD,
        )
        // 纸底 / 墨色同色相：夜纸与日纸是同一张纸，不会夜读时换一种纸感。
        assertTrue(NightPaper.hueDistance(derived.paper, ComponentPalette.BG_PAGE) < 0.02f)
        assertTrue(NightPaper.hueDistance(derived.ink, ComponentPalette.TEXT_PRIMARY) < 0.02f)
    }

    @Test
    fun `wired night preset meets contrast thresholds`() {
        val night = ReaderColorPresets.NIGHT_INK_BLACK
        assertTrue(contrast(night.ink, night.paper) >= 7.0)
        assertTrue(contrast(night.muted, night.paper) >= 4.5)
        assertTrue(contrast(night.gold, night.paper) >= 3.0)
    }

    // ── 测试内自带的 WCAG 参考实现：不引用被测类的私有函数，避免「用被测代码验证被测代码」 ──

    private fun channel(c: Long): Double {
        val v = c / 255.0
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(argb: Long): Double {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    private fun contrast(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }
}
