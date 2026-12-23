package io.legado.app.core.typeset

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * ENG-PAGE-01 横排排版参数单源测试。
 * 断言：16sp / 1.5x / 1.0x / 缩进 2 字；宣纸色 2px 噪点；朱砂进度线；翻页 400ms；
 * 缩进与行高算式系数正确。纯 JVM。
 */
class HorizontalTypeTokensTest {

    @Test
    fun `horizontal body params are frozen spec values`() {
        assertEquals(16.0, HorizontalTypeTokens.BODY_TEXT_SIZE_SP, 0.001)
        assertEquals(1.5, HorizontalTypeTokens.LINE_HEIGHT_RATIO, 0.001)
        assertEquals(1.0, HorizontalTypeTokens.LETTER_SPACING_RATIO, 0.001)
        assertEquals(2, HorizontalTypeTokens.FIRST_LINE_INDENT_CHARS)
    }

    @Test
    fun `paper noise and candlelight constants present`() {
        assertEquals("#F7F1E6", HorizontalTypeTokens.PAPER_COLOR_HEX)
        assertEquals(2, HorizontalTypeTokens.NOISE_TEXTURE_PX)
        assertEquals("top-start", HorizontalTypeTokens.CANDLELIGHT_GRAVITY)
        assertEquals("vermilion", HorizontalTypeTokens.PROGRESS_LINE_COLOR_TOKEN)
    }

    @Test
    fun `page flip duration is 400ms`() {
        assertEquals(400, HorizontalTypeTokens.PAGE_FLIP_MS)
    }

    @Test
    fun `indent and line height math use frozen ratios`() {
        val indent = HorizontalTypeTokens.indentPx(2, 16.0, 2.0)
        assertEquals(64.0, indent, 0.001)
        val lineHeight = HorizontalTypeTokens.lineHeightPx(16.0, 2.0)
        assertEquals(48.0, lineHeight, 0.001)
    }
}
