package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 剪贴板摘录格式化纯 JVM 单测：三态基本例、多行含空行、出处段缺省组合、
 * `\r\n` 不归一、空串、Markdown 连续引用块。
 *
 * 对照任务规格：PLAIN 原样返回；WITH_SOURCE 尾行 `—— ` + ` · ` 分段；
 * MARKDOWN 逐行 `> ` 引用块 + 空行 + `— ` 出处行（空格分段）。
 */
class InkClipTextTest {

    private fun format(
        f: ClipFormat,
        text: String,
        bookName: String = "",
        author: String = "",
        chapterTitle: String = "",
        page: Int = 0,
    ): String = InkClipText.format(f, text, bookName, author, chapterTitle, page)

    // ---------- PLAIN ----------

    @Test
    fun plain_singleLine_untouched() {
        val text = "黑夜给了我黑色的眼睛"
        assertEquals(text, format(ClipFormat.PLAIN, text))
    }

    @Test
    fun plain_multilineAndCrLf_untouched() {
        val text = "第一行\r\n第二行\n第三行"
        val out = format(ClipFormat.PLAIN, text)
        assertEquals(text, out)
        assertTrue(out.contains("\r\n"))
    }

    @Test
    fun plain_emptyString_returnsEmpty() {
        assertEquals("", format(ClipFormat.PLAIN, ""))
    }

    // ---------- WITH_SOURCE ----------

    @Test
    fun withSource_fullSegments() {
        val out = format(
            ClipFormat.WITH_SOURCE,
            text = "黑夜给了我黑色的眼睛",
            bookName = "子夜",
            author = "茅盾",
            chapterTitle = "第一章 黄昏",
            page = 12,
        )
        assertEquals(
            "黑夜给了我黑色的眼睛\n—— 《子夜》 · 茅盾 · 第一章 黄昏 · 第12页",
            out,
        )
    }

    @Test
    fun withSource_allEmpty_returnsTextUntouched() {
        val text = "一段没有出处的摘录"
        assertEquals(text, format(ClipFormat.WITH_SOURCE, text))
    }

    @Test
    fun withSource_bookNameOnly() {
        val out = format(ClipFormat.WITH_SOURCE, "摘录", bookName = "围城")
        assertEquals("摘录\n—— 《围城》", out)
    }

    @Test
    fun withSource_pageOnly() {
        val out = format(ClipFormat.WITH_SOURCE, "摘录", page = 8)
        assertEquals("摘录\n—— 第8页", out)
    }

    @Test
    fun withSource_authorOnly() {
        val out = format(ClipFormat.WITH_SOURCE, "摘录", author = "鲁迅")
        assertEquals("摘录\n—— 鲁迅", out)
    }

    @Test
    fun withSource_pageZeroAndChapterOnly() {
        val out = format(ClipFormat.WITH_SOURCE, "摘录", chapterTitle = "第三章", page = 0)
        assertEquals("摘录\n—— 第三章", out)
    }

    @Test
    fun withSource_multilineBodyPreserved() {
        val out = format(
            ClipFormat.WITH_SOURCE,
            text = "第一段\n第二段",
            bookName = "子夜",
            chapterTitle = "第一章",
            page = 3,
        )
        assertEquals("第一段\n第二段\n—— 《子夜》 · 第一章 · 第3页", out)
    }

    @Test
    fun withSource_emptyText_fullSource() {
        val out = format(
            ClipFormat.WITH_SOURCE,
            text = "",
            bookName = "子夜",
            author = "茅盾",
            chapterTitle = "第一章",
            page = 12,
        )
        assertEquals("\n—— 《子夜》 · 茅盾 · 第一章 · 第12页", out)
    }

    // ---------- MARKDOWN ----------

    @Test
    fun markdown_singleLine_fullSource() {
        val out = format(
            ClipFormat.MARKDOWN,
            text = "一句摘录",
            bookName = "子夜",
            author = "茅盾",
            chapterTitle = "第一章 黄昏",
            page = 12,
        )
        assertEquals(
            "> 一句摘录\n\n— 《子夜》 茅盾 第一章 黄昏 第12页",
            out,
        )
    }

    @Test
    fun markdown_multilineBlankLine_continuousQuote() {
        val out = format(
            ClipFormat.MARKDOWN,
            text = "第一段\n\n第二段",
            bookName = "子夜",
            chapterTitle = "第一章 黄昏",
        )
        assertEquals(
            "> 第一段\n> \n> 第二段\n\n— 《子夜》 第一章 黄昏",
            out,
        )
    }

    @Test
    fun markdown_allSourceEmpty_quoteBlockOnly() {
        val out = format(ClipFormat.MARKDOWN, text = "a\nb")
        assertEquals("> a\n> b", out)
    }

    @Test
    fun markdown_crLf_preserved() {
        val out = format(ClipFormat.MARKDOWN, text = "foo\r\nbar", bookName = "书")
        assertEquals("> foo\r\n> bar\n\n— 《书》", out)
        assertTrue(out.contains("\r\n"))
    }

    @Test
    fun markdown_emptyText_withSource() {
        val out = format(
            ClipFormat.MARKDOWN,
            text = "",
            bookName = "子夜",
            author = "茅盾",
            chapterTitle = "第一章",
            page = 12,
        )
        assertEquals("> \n\n— 《子夜》 茅盾 第一章 第12页", out)
    }

    @Test
    fun markdown_bookNameOnly() {
        val out = format(ClipFormat.MARKDOWN, text = "摘录", bookName = "书")
        assertEquals("> 摘录\n\n— 《书》", out)
    }
}
