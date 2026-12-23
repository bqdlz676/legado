package io.legado.app.ui.book.read.ink

import io.legado.app.ui.card.ShareBg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书摘分享卡适配层纯逻辑单测（交付 4）。
 */
class D20ShareAdapterTest {

    private fun excerpt(
        text: String = "文段",
        bookName: String = "书名",
        author: String = "作者",
        date: String = "2026-12-10",
        horizontal: Boolean = true,
        theme: ReaderTheme = ReaderTheme.PAPER_WHITE,
    ) = Excerpt(text, bookName, author, date, horizontal, theme)

    @Test
    fun `出处行作者书名拼合缺省各自回落皆空占位`() {
        assertEquals("作者 · 书名", D20ShareAdapter.source("书名", "作者"))
        assertEquals("书名", D20ShareAdapter.source("书名", ""))
        assertEquals("作者", D20ShareAdapter.source("", "作者"))
        assertEquals("落文书摘", D20ShareAdapter.source("", ""))
    }

    @Test
    fun `文段空白占位不截断原文`() {
        assertEquals("（无书摘正文）", D20ShareAdapter.safeText("   "))
        assertEquals("原文", D20ShareAdapter.safeText("  原文  "))
    }

    @Test
    fun `竖排卡片与阅读方向反相纯黑复用深墨底`() {
        val params = D20ShareAdapter.build(excerpt(horizontal = false, theme = ReaderTheme.PURE_BLACK))
        assertTrue(params.vertical)
        assertEquals(ShareBg.Dark, params.bg)

        val light = D20ShareAdapter.build(excerpt(horizontal = true, theme = ReaderTheme.PAPER_WHITE))
        assertFalse(light.vertical)
        assertEquals(ShareBg.Paper, light.bg)
        assertEquals(ShareBg.EyeCare, D20ShareAdapter.build(excerpt(theme = ReaderTheme.EYE_CARE)).bg)
        assertEquals(ShareBg.Dark, D20ShareAdapter.build(excerpt(theme = ReaderTheme.DARK)).bg)
    }

    @Test
    fun `分享入口无选中不产出卡片入参`() {
        val state = D20ShareEntryState()
        assertNull(state.prepare("书名", "作者", "2026-12-10", true, ReaderTheme.PAPER_WHITE))

        state.select("选中文段", "第三章")
        val params = state.prepare("书名", "作者", "2026-12-10", true, ReaderTheme.EYE_CARE)
        assertEquals("选中文段", params?.text)
        assertEquals("作者 · 书名", params?.source)
        state.clear()
        assertNull(state.prepare("书名", "作者", "2026-12-10", true, ReaderTheme.PAPER_WHITE))
    }
}
