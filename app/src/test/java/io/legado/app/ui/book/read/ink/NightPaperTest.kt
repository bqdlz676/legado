package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
