package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 槽文本最终颜色（H5 暗色 / 低对比保底）单测（纯 JVM）。
 *
 * 口径：`colorArgb == 0` → 兜底色；显式色与页面底色对比 < 3:1 → 退回兜底色；否则原色。
 */
class InkChromeReadableColorTest {

    private val pageBg = 0xFFF7F1E6.toInt()
    private val secondary = 0xFF6B6257.toInt()

    @Test
    fun `默认色直接用兜底 secondary`() {
        val color = InkChromeStyles.readableColor(
            style = ChromeTextStyle(colorArgb = 0),
            backgroundArgb = pageBg,
            fallbackArgb = secondary,
        )
        assertEquals(secondary, color)
    }

    @Test
    fun `显式色与该书底色对比足够时原样使用`() {
        val userColor = 0xFF1A1A1A.toInt()
        val color = InkChromeStyles.readableColor(
            style = ChromeTextStyle(colorArgb = userColor),
            backgroundArgb = pageBg,
            fallbackArgb = secondary,
        )
        assertEquals(userColor, color)
    }

    @Test
    fun `显式色与底色几乎同色时退回兜底色`() {
        val nearBg = 0xFFF5EFE4.toInt()
        val color = InkChromeStyles.readableColor(
            style = ChromeTextStyle(colorArgb = nearBg),
            backgroundArgb = pageBg,
            fallbackArgb = secondary,
        )
        assertEquals(secondary, color)
    }

    @Test
    fun `暗底亮字可比时保留用户显式色`() {
        val darkBg = 0xFF14120F.toInt()
        val lightText = 0xFFE8E1D2.toInt()
        val color = InkChromeStyles.readableColor(
            style = ChromeTextStyle(colorArgb = lightText),
            backgroundArgb = darkBg,
            fallbackArgb = secondary,
        )
        assertEquals(lightText, color)
    }

    @Test
    fun `自定义最低对比度阈值生效`() {
        val midGray = 0xFF8A8378.toInt()
        val strict = InkChromeStyles.readableColor(
            style = ChromeTextStyle(colorArgb = midGray),
            backgroundArgb = pageBg,
            fallbackArgb = secondary,
            minRatio = 6.0,
        )
        assertEquals(secondary, strict)
        val loose = InkChromeStyles.readableColor(
            style = ChromeTextStyle(colorArgb = midGray),
            backgroundArgb = pageBg,
            fallbackArgb = secondary,
            minRatio = 1.0,
        )
        assertEquals(midGray, loose)
    }

    @Test
    fun `兜底色与底色相同也不崩 只回兜底色`() {
        val color = InkChromeStyles.readableColor(
            style = ChromeTextStyle(colorArgb = pageBg),
            backgroundArgb = pageBg,
            fallbackArgb = pageBg,
        )
        assertEquals(pageBg, color)
    }
}
