package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.ink.InkLinkTarget.Anchor
import io.legado.app.ui.book.read.ink.InkLinkTarget.External
import io.legado.app.ui.book.read.ink.InkLinkTarget.FootnoteRef
import io.legado.app.ui.book.read.ink.InkLinkTarget.InternalChapter
import io.legado.app.ui.book.read.ink.InkLinkTarget.Unresolved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 链接分类 / 复制裁决单测（对账 L-1、L-3、L-4、E-6）。
 *
 * 覆盖：外部 scheme、脚注方案、章内锚点、内部章、空链接、复制文本兜底顺序。
 */
class InkLinkRouterTest {

    @Test
    fun `http 与 https 判外部链接`() {
        assertEquals(External("https://example.com/a"), InkLinkRouter.classify("https://example.com/a"))
        assertEquals(External("http://example.com/b"), InkLinkRouter.classify("http://example.com/b"))
        assertTrue(InkLinkRouter.isExternal("HTTPS://example.com"))
    }

    @Test
    fun `mailto 与 tel 判外部链接`() {
        assertEquals(External("mailto:a@example.com"), InkLinkRouter.classify("mailto:a@example.com"))
        assertEquals(External("tel:10086"), InkLinkRouter.classify("tel:10086"))
        assertTrue(InkLinkRouter.isExternal("tel:10086"))
    }

    @Test
    fun `footnote 与 note 方案判脚注引用`() {
        assertEquals(FootnoteRef("1"), InkLinkRouter.classify("footnote:1"))
        assertEquals(FootnoteRef("3"), InkLinkRouter.classify("note:3"))
        assertEquals(FootnoteRef("7"), InkLinkRouter.classify("Footnote:7"))
    }

    @Test
    fun `note 大写前缀同样忽略大小写剥离方案`() {
        assertEquals(FootnoteRef("3"), InkLinkRouter.classify("NOTE:3"))
    }

    @Test
    fun `井号片段判章内锚点`() {
        assertEquals(Anchor("note-1"), InkLinkRouter.classify("#note-1"))
        assertEquals(Anchor("section-2"), InkLinkRouter.classify("#section-2"))
    }

    @Test
    fun `自定义 scheme 判内部章 裸片段判锚点`() {
        assertEquals(InternalChapter("legado://chapter/12"), InkLinkRouter.classify("legado://chapter/12"))
        assertEquals(Anchor("chapter/12"), InkLinkRouter.classify("chapter/12"))
    }

    @Test
    fun `空白链接判 unresolved 不复制`() {
        assertEquals(Unresolved, InkLinkRouter.classify(null))
        assertEquals(Unresolved, InkLinkRouter.classify("   "))
        assertNull(InkLinkRouter.copyText(visible = null, url = null))
        assertNull(InkLinkRouter.copyText(visible = "", url = ""))
    }

    @Test
    fun `复制优先可见文本 可见为空回退原始 URL`() {
        assertEquals("章节标题", InkLinkRouter.copyText(visible = "章节标题", url = "https://example.com"))
        assertEquals("https://example.com", InkLinkRouter.copyText(visible = "  ", url = "https://example.com"))
        assertEquals("footnote:1", InkLinkRouter.copyText(visible = "", url = "footnote:1"))
    }
}
