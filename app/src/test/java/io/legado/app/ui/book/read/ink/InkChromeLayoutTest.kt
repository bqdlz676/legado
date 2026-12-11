package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 浮层排版纯判定单测（H13 空态 / 异常态收口）。
 *
 * 只测 [InkChromeLayout]：整行是否绘制、空槽 / 纯空白收口、行数上限夹取；
 * 不触 Compose 测量、不触 View、不触配置持久化。
 */
class InkChromeLayoutTest {

    @Test
    fun `row not drawn when upstream visibility closed even with text`() {
        assertFalse(InkChromeLayout.needsRow("书名", "", "", upstreamVisible = false))
    }

    @Test
    fun `row drawn when upstream visible and one slot has text`() {
        assertTrue(InkChromeLayout.needsRow("", "章节标题", "", upstreamVisible = true))
    }

    @Test
    fun `row not drawn when all three slots are empty strings`() {
        assertFalse(InkChromeLayout.needsRow("", "", "", upstreamVisible = true))
    }

    @Test
    fun `row not drawn when all three slots are half-width spaces`() {
        assertFalse(InkChromeLayout.needsRow("   ", "  ", "    ", upstreamVisible = true))
    }

    @Test
    fun `row not drawn when all three slots are full-width whitespace`() {
        assertFalse(InkChromeLayout.needsRow("\u3000", "\u3000\u3000", "", upstreamVisible = true))
    }

    @Test
    fun `mixed blank and text slot keeps row`() {
        assertTrue(InkChromeLayout.needsRow("   ", "阅读中", "\u3000", upstreamVisible = true))
    }

    @Test
    fun `slot empty recognizes blank text but keeps padded text`() {
        assertTrue(InkChromeLayout.slotIsEmpty(""))
        assertTrue(InkChromeLayout.slotIsEmpty("   "))
        assertTrue(InkChromeLayout.slotIsEmpty("\u3000"))
        assertFalse(InkChromeLayout.slotIsEmpty("a"))
        assertFalse(InkChromeLayout.slotIsEmpty(" 章节 "))
    }

    @Test
    fun `slot max lines coerced at least one`() {
        assertEquals(1, InkChromeLayout.slotMaxLines(ChromeTextStyle()))
        assertEquals(3, InkChromeLayout.slotMaxLines(ChromeTextStyle(maxLines = 3)))
        assertEquals(1, InkChromeLayout.slotMaxLines(ChromeTextStyle(maxLines = 0)))
        assertEquals(1, InkChromeLayout.slotMaxLines(ChromeTextStyle(maxLines = -2)))
    }
}
