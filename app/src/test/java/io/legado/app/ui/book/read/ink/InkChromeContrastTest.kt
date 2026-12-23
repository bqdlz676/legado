package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对比度纯函数单测（离线 JVM，不触 Android / 主题 / View）。
 *
 * 覆盖：黑白 21、同色 1、纯红 / 绿 / 蓝对白标准值、对称互换、零输入不崩、
 * meetsWcag 三档边界（3.0 / 4.5 / 7.0）、ensureReadable 三策略（AS_IS / ADJUSTED / FALLBACK）、
 * 半透明 alpha 忽略、结果夹取 1..21、旧口径 pickReadableOn 兼容。
 */
class InkChromeContrastTest {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val pureRed = 0xFFFF0000.toInt()
    private val pureGreen = 0xFF00FF00.toInt()
    private val pureBlue = 0xFF0000FF.toInt()
    private val defaultFg = 0xFF5C4F3A.toInt()

    @Test
    fun `白字黑底对比度 21`() {
        assertEquals(21.0, InkChromeContrast.contrastRatio(white, black), 1e-9)
    }

    @Test
    fun `同色对比度 1`() {
        assertEquals(1.0, InkChromeContrast.contrastRatio(black, black), 1e-9)
        assertEquals(1.0, InkChromeContrast.contrastRatio(white, white), 1e-9)
    }

    @Test
    fun `纯红对白对比度约 3·998`() {
        // WCAG 标准值：红(255,0,0) 对白 ≈ 3.9985，容差 1e-3。
        assertEquals(3.998, InkChromeContrast.contrastRatio(pureRed, white), 1e-3)
    }

    @Test
    fun `纯绿对白对比度约 1·372`() {
        // WCAG 标准值：绿(0,255,0) 对白 ≈ 1.3722，容差 1e-3。
        assertEquals(1.372, InkChromeContrast.contrastRatio(pureGreen, white), 1e-3)
    }

    @Test
    fun `纯蓝对白对比度约 8·592`() {
        // WCAG 标准值：蓝(0,0,255) 对白 ≈ 8.5925，容差 1e-3。
        assertEquals(8.592, InkChromeContrast.contrastRatio(pureBlue, white), 1e-3)
    }

    @Test
    fun `对比度对称 前景背景互换相等`() {
        assertEquals(
            InkChromeContrast.contrastRatio(pureGreen, white),
            InkChromeContrast.contrastRatio(white, pureGreen),
            1e-9,
        )
        assertEquals(
            InkChromeContrast.contrastRatio(pureRed, black),
            InkChromeContrast.contrastRatio(black, pureRed),
            1e-9,
        )
        val gray = 0xFF808080.toInt()
        assertEquals(
            InkChromeContrast.contrastRatio(gray, white),
            InkChromeContrast.contrastRatio(white, gray),
            1e-9,
        )
    }

    @Test
    fun `零输入按黑色处理不崩`() {
        assertEquals(0.0, InkChromeContrast.relativeLuminance(0), 1e-9)
        assertEquals(1.0, InkChromeContrast.contrastRatio(0, 0), 1e-9)
        assertEquals(21.0, InkChromeContrast.contrastRatio(0, white), 1e-9)
    }

    @Test
    fun `meetsWcag AA_NORMAL 边界 4·5 两侧`() {
        // #777777 对白 4.4781 < 4.5 不达标；#767676 对白 4.5422 ≥ 4.5 达标。
        val below = 0xFF777777.toInt()
        val above = 0xFF767676.toInt()
        assertEquals(4.478, InkChromeContrast.contrastRatio(below, white), 1e-3)
        assertEquals(4.542, InkChromeContrast.contrastRatio(above, white), 1e-3)
        assertFalse(InkChromeContrast.meetsWcag(below, white, InkChromeContrast.WcagLevel.AA_NORMAL))
        assertTrue(InkChromeContrast.meetsWcag(above, white, InkChromeContrast.WcagLevel.AA_NORMAL))
    }

    @Test
    fun `meetsWcag AA_LARGE 边界 3·0 两侧`() {
        // #959595 对白 2.9953 < 3.0 不达标；#949494 对白 3.0335 ≥ 3.0 达标。
        val below = 0xFF959595.toInt()
        val above = 0xFF949494.toInt()
        assertEquals(2.995, InkChromeContrast.contrastRatio(below, white), 1e-3)
        assertEquals(3.034, InkChromeContrast.contrastRatio(above, white), 1e-3)
        assertFalse(InkChromeContrast.meetsWcag(below, white, InkChromeContrast.WcagLevel.AA_LARGE))
        assertTrue(InkChromeContrast.meetsWcag(above, white, InkChromeContrast.WcagLevel.AA_LARGE))
    }

    @Test
    fun `meetsWcag AAA_NORMAL 边界 7·0 两侧`() {
        // #5A5A5A 对白 6.8969 < 7.0 不达标；#595959 对白 7.0047 ≥ 7.0 达标。
        val below = 0xFF5A5A5A.toInt()
        val above = 0xFF595959.toInt()
        assertEquals(6.897, InkChromeContrast.contrastRatio(below, white), 1e-3)
        assertEquals(7.005, InkChromeContrast.contrastRatio(above, white), 1e-3)
        assertFalse(InkChromeContrast.meetsWcag(below, white, InkChromeContrast.WcagLevel.AAA_NORMAL))
        assertTrue(InkChromeContrast.meetsWcag(above, white, InkChromeContrast.WcagLevel.AAA_NORMAL))
    }

    @Test
    fun `ensureReadable 原色达标 AS_IS 保留原色`() {
        val result = InkChromeContrast.ensureReadable(white, black, black)
        assertEquals(white, result.colorArgb)
        assertEquals(InkChromeContrast.ReadableStrategy.AS_IS, result.strategy)
        assertTrue(InkChromeContrast.contrastRatio(result.colorArgb, black) >= 4.5)
    }

    @Test
    fun `ensureReadable 浅色底深墨 AS_IS`() {
        // #1A1410 墨色 on #F7F1E6 宣纸底，对比度 16.22，本来达标。
        val ink = 0xFF1A1410.toInt()
        val page = 0xFFF7F1E6.toInt()
        val result = InkChromeContrast.ensureReadable(ink, page, white)
        assertEquals(ink, result.colorArgb)
        assertEquals(InkChromeContrast.ReadableStrategy.AS_IS, result.strategy)
    }

    @Test
    fun `ensureReadable 红对白微调 ADJUSTED 达标`() {
        // 纯红对白 3.998 < 4.5，朝黑推到刚好达标；结果 ≠ 原色且达标。
        val result = InkChromeContrast.ensureReadable(pureRed, white, black)
        assertEquals(InkChromeContrast.ReadableStrategy.ADJUSTED, result.strategy)
        assertTrue(result.colorArgb != pureRed)
        assertTrue(InkChromeContrast.contrastRatio(result.colorArgb, white) >= 4.5)
    }

    @Test
    fun `ensureReadable 中灰对白微调 ADJUSTED 达标`() {
        // #777777 对白 4.478 < 4.5，朝黑推到刚好达标。
        val midGray = 0xFF777777.toInt()
        val result = InkChromeContrast.ensureReadable(midGray, white, black)
        assertEquals(InkChromeContrast.ReadableStrategy.ADJUSTED, result.strategy)
        assertTrue(result.colorArgb != midGray)
        assertTrue(InkChromeContrast.contrastRatio(result.colorArgb, white) >= 4.5)
    }

    @Test
    fun `ensureReadable 中点灰底 AAA 推不动 FALLBACK`() {
        // #777777 on #777777：黑 / 白两端点对该灰底都到不了 7.0 → FALLBACK。
        val midGray = 0xFF777777.toInt()
        val fallback = white
        val result = InkChromeContrast.ensureReadable(
            fgArgb = midGray,
            bgArgb = midGray,
            fallbackArgb = fallback,
            level = InkChromeContrast.WcagLevel.AAA_NORMAL,
        )
        assertEquals(fallback, result.colorArgb)
        assertEquals(InkChromeContrast.ReadableStrategy.FALLBACK, result.strategy)
    }

    @Test
    fun `ensureReadable 中灰底 AAA 推不动 FALLBACK`() {
        // #888888 on #888888：两端点对比度均 < 7.0 → FALLBACK 返回兜底色。
        val gray = 0xFF888888.toInt()
        val fallback = black
        val result = InkChromeContrast.ensureReadable(
            fgArgb = gray,
            bgArgb = gray,
            fallbackArgb = fallback,
            level = InkChromeContrast.WcagLevel.AAA_NORMAL,
        )
        assertEquals(fallback, result.colorArgb)
        assertEquals(InkChromeContrast.ReadableStrategy.FALLBACK, result.strategy)
    }

    @Test
    fun `半透明 alpha 忽略 与不透明同值`() {
        val opaque = 0xFF5C4F3A.toInt()
        val halfAlpha = 0x805C4F3A.toInt()
        assertEquals(
            InkChromeContrast.relativeLuminance(opaque),
            InkChromeContrast.relativeLuminance(halfAlpha),
            1e-9,
        )
        assertEquals(
            InkChromeContrast.contrastRatio(opaque, white),
            InkChromeContrast.contrastRatio(halfAlpha, white),
            1e-9,
        )
    }

    @Test
    fun `alpha 全零按黑色处理`() {
        val transparent = 0x00000000
        assertEquals(0.0, InkChromeContrast.relativeLuminance(transparent), 1e-9)
        assertEquals(1.0, InkChromeContrast.contrastRatio(transparent, black), 1e-9)
        assertEquals(21.0, InkChromeContrast.contrastRatio(transparent, white), 1e-9)
    }

    @Test
    fun `对比度结果夹在 1 到 21 不越界`() {
        val same = InkChromeContrast.contrastRatio(black, black)
        assertTrue(same >= InkChromeContrast.MIN_CONTRAST)
        assertTrue(same <= InkChromeContrast.MAX_CONTRAST)
        val mono = InkChromeContrast.contrastRatio(white, white)
        assertTrue(mono in InkChromeContrast.MIN_CONTRAST..InkChromeContrast.MAX_CONTRAST)
    }

    @Test
    fun `深灰对白对比度高于浅灰对白`() {
        val darkGray = 0xFF333333.toInt()
        val lightGray = 0xFFCCCCCC.toInt()
        assertTrue(
            InkChromeContrast.contrastRatio(darkGray, white) >
                InkChromeContrast.contrastRatio(lightGray, white),
        )
    }

    @Test
    fun `pickReadableOn 旧口径达标不回退`() {
        // 白字落黑底：21 ≥ 3.0，保留首选白色。
        assertEquals(white, InkChromeContrast.pickReadableOn(black, white, black))
    }

    @Test
    fun `pickReadableOn 旧口径不达标回退兜底`() {
        // 黑字落黑底：1 < 3.0，回退白色。
        assertEquals(white, InkChromeContrast.pickReadableOn(black, black, white))
    }

    @Test
    fun `默认前景浅底达标暗底不达标 呼应对照表`() {
        // 默认前景 #5C4F3A（InkTokens.textSecondary）：宣纸底 7.971 达标；暗底 #121212 2.350 不达标。
        val page = 0xFFF7F1E6.toInt()
        val darkBg = 0xFF121212.toInt()
        assertTrue(InkChromeContrast.meetsWcag(defaultFg, page, InkChromeContrast.WcagLevel.AA_NORMAL))
        assertFalse(InkChromeContrast.meetsWcag(defaultFg, darkBg, InkChromeContrast.WcagLevel.AA_NORMAL))
    }
}
