package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W84 接线单测（纯 JVM）：`InkChromeStyles.readableColor` 已把显式色 / 有效前景接到
 * `InkChromeContrast.ensureReadable`（AA_NORMAL 4.5）；底色不可知落回旧 `pickReadableOn`；
 * `strictContrast = false` 逐字节回归旧路径。
 *
 * 口径：对比度反算一律走 [InkChromeContrast.contrastRatio]，不手算数值。
 */
class InkChromeW84ReadableWireTest {

    /** 默认前景（`InkTokens.textSecondary` 基线 #5C4F3A）。 */
    private val defaultFg = 0xFF5C4F3A.toInt()

    /** 深墨显式前景（浅底正文口径）。 */
    private val inkFg = 0xFF1A1410.toInt()

    /** 暗底样本：纯黑 / 常用暗色 / 深色 GitHub 底。 */
    private val darkBgs = listOf(
        0xFF000000.toInt(),
        0xFF121212.toInt(),
        0xFF1E1E1E.toInt(),
        0xFF2B2B2B.toInt(),
        0xFF0D1117.toInt(),
    )

    /** 浅底样本：纯白 / 宣纸白 / 米黄纸。 */
    private val lightBgs = listOf(
        0xFFFFFFFF.toInt(),
        0xFFFAF9F6.toInt(),
        0xFFFFFBEA.toInt(),
    )

    private fun readable(style: ChromeTextStyle, bg: Int, fallback: Int = defaultFg): Int =
        InkChromeStyles.readableColor(
            style = style,
            backgroundArgb = bg,
            fallbackArgb = fallback,
        )

    // ---- 暗底 5 个 × 默认前景 #5C4F3A：接线后最终色对比度 ≥ 4.5 ----

    @Test
    fun `暗底纯黑 接线后对比度不低于 4·5`() {
        val bg = darkBgs[0]
        val result = readable(ChromeTextStyle(colorArgb = defaultFg), bg)
        assertTrue("纯黑底 ratio=${InkChromeContrast.contrastRatio(result, bg)}",
            InkChromeContrast.contrastRatio(result, bg) >= 4.5)
    }

    @Test
    fun `暗底 121212 接线后对比度不低于 4·5`() {
        val bg = darkBgs[1]
        val result = readable(ChromeTextStyle(colorArgb = defaultFg), bg)
        assertTrue("#121212 底 ratio=${InkChromeContrast.contrastRatio(result, bg)}",
            InkChromeContrast.contrastRatio(result, bg) >= 4.5)
    }

    @Test
    fun `暗底 1E1E1E 接线后对比度不低于 4·5`() {
        val bg = darkBgs[2]
        val result = readable(ChromeTextStyle(colorArgb = defaultFg), bg)
        assertTrue("#1E1E1E 底 ratio=${InkChromeContrast.contrastRatio(result, bg)}",
            InkChromeContrast.contrastRatio(result, bg) >= 4.5)
    }

    @Test
    fun `暗底 2B2B2B 接线后对比度不低于 4·5`() {
        val bg = darkBgs[3]
        val result = readable(ChromeTextStyle(colorArgb = defaultFg), bg)
        assertTrue("#2B2B2B 底 ratio=${InkChromeContrast.contrastRatio(result, bg)}",
            InkChromeContrast.contrastRatio(result, bg) >= 4.5)
    }

    @Test
    fun `暗底 0D1117 接线后对比度不低于 4·5`() {
        val bg = darkBgs[4]
        val result = readable(ChromeTextStyle(colorArgb = defaultFg), bg)
        assertTrue("#0D1117 底 ratio=${InkChromeContrast.contrastRatio(result, bg)}",
            InkChromeContrast.contrastRatio(result, bg) >= 4.5)
    }

    // ---- 浅底 3 个：深墨 / 默认前景原色不变（AS_IS），不许把浅底正文推白 ----

    @Test
    fun `浅底纯白 深墨原色保留`() {
        val bg = lightBgs[0]
        assertEquals(inkFg, readable(ChromeTextStyle(colorArgb = inkFg), bg))
    }

    @Test
    fun `浅底 FAF9F6 深墨原色保留`() {
        val bg = lightBgs[1]
        assertEquals(inkFg, readable(ChromeTextStyle(colorArgb = inkFg), bg))
    }

    @Test
    fun `浅底 FFFBEA 深墨原色保留`() {
        val bg = lightBgs[2]
        assertEquals(inkFg, readable(ChromeTextStyle(colorArgb = inkFg), bg))
    }

    @Test
    fun `浅底纯白 默认前景原色保留`() {
        val bg = lightBgs[0]
        assertEquals(defaultFg, readable(ChromeTextStyle(colorArgb = defaultFg), bg))
    }

    // ---- 底色不可知（未提供 / 透明）：落回旧路径，不猜底色、不抛 ----

    @Test
    fun `底色全零未提供 落回旧路径且不抛`() {
        val bg = 0
        val style = ChromeTextStyle(colorArgb = defaultFg)
        val expected = InkChromeContrast.pickReadableOn(bg, defaultFg, defaultFg, 3.0)
        assertEquals(expected, readable(style, bg))
    }

    @Test
    fun `底色半透明 alpha 0x80 落回旧路径且不抛`() {
        val bg = 0x80121212.toInt()
        val style = ChromeTextStyle(colorArgb = defaultFg)
        val expected = InkChromeContrast.pickReadableOn(bg, defaultFg, defaultFg, 3.0)
        assertEquals(expected, readable(style, bg))
    }

    @Test
    fun `底色未提供且默认色 直取兜底色`() {
        val bg = 0
        val result = readable(ChromeTextStyle(colorArgb = 0), bg)
        assertEquals(defaultFg, result)
    }

    // ---- strictContrast = false：逐字节回归旧 pickReadableOn ----

    @Test
    fun `strict=false 暗底亮字 与旧路径同值`() {
        val bg = darkBgs[1]
        val lightFg = 0xFFE8E1D2.toInt()
        val style = ChromeTextStyle(colorArgb = lightFg)
        val expected = InkChromeContrast.pickReadableOn(bg, lightFg, defaultFg, 3.0)
        val actual = InkChromeStyles.readableColor(
            style = style,
            backgroundArgb = bg,
            fallbackArgb = defaultFg,
            strictContrast = false,
        )
        assertEquals(expected, actual)
    }

    @Test
    fun `strict=false 浅底近底色 与旧路径同值`() {
        val bg = lightBgs[0]
        val nearBg = 0xFFF2EBDD.toInt()
        val style = ChromeTextStyle(colorArgb = nearBg)
        val expected = InkChromeContrast.pickReadableOn(bg, nearBg, defaultFg, 3.0)
        val actual = InkChromeStyles.readableColor(
            style = style,
            backgroundArgb = bg,
            fallbackArgb = defaultFg,
            strictContrast = false,
        )
        assertEquals(expected, actual)
    }

    @Test
    fun `strict=false 暗底暗字 与旧路径同值`() {
        val bg = darkBgs[2]
        val style = ChromeTextStyle(colorArgb = defaultFg)
        val expected = InkChromeContrast.pickReadableOn(bg, defaultFg, defaultFg, 3.0)
        val actual = InkChromeStyles.readableColor(
            style = style,
            backgroundArgb = bg,
            fallbackArgb = defaultFg,
            strictContrast = false,
        )
        assertEquals(expected, actual)
    }

    @Test
    fun `strict=false 浅底深墨 与旧路径同值`() {
        val bg = lightBgs[1]
        val style = ChromeTextStyle(colorArgb = inkFg)
        val expected = InkChromeContrast.pickReadableOn(bg, inkFg, defaultFg, 3.0)
        val actual = InkChromeStyles.readableColor(
            style = style,
            backgroundArgb = bg,
            fallbackArgb = defaultFg,
            strictContrast = false,
        )
        assertEquals(expected, actual)
    }

    // ---- 补充：默认色（colorArgb=0）在暗底也走 4.5 裁决 ----

    @Test
    fun `默认色在暗底 经裁决后对比度不低于 4·5`() {
        val bg = darkBgs[1]
        val result = readable(ChromeTextStyle(colorArgb = 0), bg)
        assertTrue("默认色暗底 ratio=${InkChromeContrast.contrastRatio(result, bg)}",
            InkChromeContrast.contrastRatio(result, bg) >= 4.5)
    }
}
