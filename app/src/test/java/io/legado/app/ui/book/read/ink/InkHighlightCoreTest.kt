package io.legado.app.ui.book.read.ink

import io.legado.app.data.entities.BookHighlight
import io.legado.app.help.HighlightStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮锚点 / 落库 / 去重 / 截断 / 重叠合并纯 JVM 单测。
 *
 * 对照《行为规格-选区高亮.md》§1.3 锚点换算、§5.1 新建高亮、§5.2 重叠合并、§5.4 批注、§7 空态异常。
 */
class InkHighlightCoreTest {

    private fun highlight(
        bookText: String,
        bodyStart: Int,
        bodyEnd: Int,
        titleLength: Int = 0,
        note: String = "",
        color: Int = 0,
    ) = BookHighlight(
        bookUrl = "book-1",
        chapterUrl = "chapter-1",
        bookName = "书名",
        bookAuthor = "作者",
        chapterIndex = 0,
        chapterPos = bodyStart + titleLength,
        chapterPosEnd = bodyEnd + titleLength,
        layoutTitleLength = titleLength,
        chapterName = "章节名",
        bookText = bookText,
        note = note,
        color = color,
    )

    private fun draft(text: String, start: Int, end: Int) = InkSelectionDraft(
        start = InkSelectionAnchor(start, 0),
        end = InkSelectionAnchor(end, 0),
        level = InkSelectionLevel.GLYPH,
        selectedText = text,
    )

    @Test
    fun `空正文未排版直接折算正文锚点`() {
        val hit = InkHighlightCore.anchorHighlights(
            listOf(highlight("beta", 2, 6, titleLength = 4)),
            bodyText = "",
            titleLength = 4,
        )
        assertEquals(1, hit.size)
        assertEquals(2, hit.first().anchor.start)
        assertEquals(6, hit.first().anchor.end)
    }

    @Test
    fun `摘录仍在原位锚点保持不变`() {
        val hit = InkHighlightCore.anchorHighlights(
            listOf(highlight("beta", 6, 10)),
            bodyText = "alpha beta gamma",
            titleLength = 0,
        )
        assertEquals(6, hit.first().anchor.start)
        assertEquals(10, hit.first().anchor.end)
    }

    @Test
    fun `摘录移动后按正文重新定位`() {
        val hit = InkHighlightCore.anchorHighlights(
            listOf(highlight("beta", 2, 6)),
            bodyText = "alpha beta gamma",
            titleLength = 0,
        )
        assertEquals(6, hit.first().anchor.start)
        assertEquals(10, hit.first().anchor.end)
    }

    @Test
    fun `摘录找不到锚点记录被丢弃`() {
        val hit = InkHighlightCore.anchorHighlights(
            listOf(highlight("zeta", 6, 10)),
            bodyText = "alpha beta gamma",
            titleLength = 0,
        )
        assertTrue(hit.isEmpty())
    }

    @Test
    fun `同锚点新建复用既有记录不重复插入`() {
        val existing = highlight("beta", 6, 10)
        val hits = InkHighlightCore.anchorHighlights(listOf(existing), "alpha beta gamma", 0)
        val built = InkHighlightCore.buildDraftHighlight(
            bookUrl = "book-1",
            bookName = "书名",
            bookAuthor = "作者",
            chapterUrl = "chapter-1",
            chapterIndex = 0,
            chapterName = "章节名",
            draft = draft("beta", 6, 10),
            titleLength = 0,
            style = HighlightStyle(fill = 0x80FFF176.toInt()),
            existing = hits,
        )
        assertTrue(built === existing)
    }

    @Test
    fun `空选区拒绝落库`() {
        val built = InkHighlightCore.buildDraftHighlight(
            bookUrl = "book-1",
            bookName = "书名",
            bookAuthor = "作者",
            chapterUrl = "chapter-1",
            chapterIndex = 0,
            chapterName = "章节名",
            draft = draft("ab", 6, 6),
            titleLength = 0,
            style = HighlightStyle(),
            existing = emptyList(),
        )
        assertNull(built)
    }

    @Test
    fun `纯空白摘录拒绝落库`() {
        val built = InkHighlightCore.buildDraftHighlight(
            bookUrl = "book-1",
            bookName = "书名",
            bookAuthor = "作者",
            chapterUrl = "chapter-1",
            chapterIndex = 0,
            chapterName = "章节名",
            draft = draft("\n\r", 0, 2),
            titleLength = 0,
            style = HighlightStyle(),
            existing = emptyList(),
        )
        assertNull(built)
    }

    @Test
    fun `标题长度未知拒绝落库`() {
        val built = InkHighlightCore.buildDraftHighlight(
            bookUrl = "book-1",
            bookName = "书名",
            bookAuthor = "作者",
            chapterUrl = "chapter-1",
            chapterIndex = 0,
            chapterName = "章节名",
            draft = draft("beta", 6, 10),
            titleLength = -1,
            style = HighlightStyle(),
            existing = emptyList(),
        )
        assertNull(built)
    }

    @Test
    fun `摘录与备注按上限截断`() {
        val (text, note) = InkHighlightCore.clampNote(
            bookText = "x".repeat(InkHighlightCore.MAX_BOOK_TEXT_LENGTH + 10),
            note = "n".repeat(InkHighlightCore.MAX_NOTE_LENGTH + 10),
        )
        assertEquals(InkHighlightCore.MAX_BOOK_TEXT_LENGTH, text.length)
        assertEquals(InkHighlightCore.MAX_NOTE_LENGTH, note.length)
    }

    @Test
    fun `重叠样式逐层合并填充后者覆盖加粗相或`() {
        val merged = InkHighlightCore.mergeStyles(
            listOf(
                HighlightStyle(fill = 0x80FFF176.toInt(), bold = false),
                HighlightStyle(fill = 0x804FC3F7.toInt(), bold = true),
            ),
        )
        assertEquals(0x804FC3F7.toInt(), merged.fill)
        assertTrue(merged.bold)
    }

    @Test
    fun `命中测试取最后一条相交高亮`() {
        val hits = InkHighlightCore.anchorHighlights(
            listOf(highlight("alpha", 0, 5), highlight("beta", 3, 8)),
            bodyText = "alpha beta gamma",
            titleLength = 0,
        )
        assertEquals("alpha", InkHighlightCore.hitAt(hits, 1)?.bookText)
        assertEquals("beta", InkHighlightCore.hitAt(hits, 4)?.bookText)
        assertNull(InkHighlightCore.hitAt(hits, 9))
    }

    @Test
    fun `顶层色列非零优先于样式内颜色`() {
        val entity = highlight("beta", 6, 10, color = 0xFFD32F2F.toInt())
        assertEquals(0xFFD32F2F.toInt(), InkHighlightCore.resolvedColor(entity, 0xFF1976D2.toInt()))
        val legacy = highlight("beta", 6, 10)
        assertEquals(0xFF1976D2.toInt(), InkHighlightCore.resolvedColor(legacy, 0xFF1976D2.toInt()))
    }
}
