package io.legado.app.ui.book.read.ink

import io.legado.app.data.entities.BookHighlight
import io.legado.app.help.HighlightStyle
import io.legado.app.ui.book.read.vertical.CharCell
import io.legado.app.ui.book.read.vertical.Column
import io.legado.app.ui.book.read.vertical.VerticalPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * N05 链路单测：正文选中文本 → 高亮内核（纯 JVM 段）。
 *
 * 链路：引擎流下标 --[InkSelectionSource]--> 正文字位槽 → [InkSelectionCore] 吸附出草稿
 * →（含端 → 不含端换算）→ [InkHighlightCore.buildDraftHighlight] 造实体
 * → [InkHighlightCore.anchorHighlights] 回锚 → [InkHighlightRenderCore.bandsForPage] 出渲染带。
 * 落库（`ReadBook.addHighlight`）与 UI 宿主不在此测内（需 Android / 云端 CI）。
 */
class InkSelectionChainTest {

    private val bodyText = "子曰学而\n时习之"
    private val titleLength = 3
    private val stream = InkSelectionSource.of("第一章", bodyText)

    /** 本测试统一用的高亮底色（与 HighlightStyles.presets 首个一致）。 */
    private val fill = 0x80FFF176.toInt()

    private fun page(): VerticalPage = VerticalPage(
        columns = listOf(
            Column(
                cells = (0 until stream.cellCount).map { offset ->
                    CharCell('x', offset, offset * 10f, 0f, 10f, 10f)
                },
                left = 0f,
                top = 0f,
            ),
        ),
        pageIndex = 0,
        progress = 0f,
    )

    private fun highlight(
        bookText: String,
        bodyStart: Int,
        bodyEnd: Int,
        note: String = "",
    ) = BookHighlight(
        bookUrl = "book-1",
        chapterUrl = "chapter-1",
        bookName = "书",
        bookAuthor = "人",
        chapterIndex = 0,
        chapterPos = bodyStart + titleLength,
        chapterPosEnd = bodyEnd + titleLength,
        layoutTitleLength = titleLength,
        chapterName = "第一章",
        bookText = bookText,
        note = note,
    ).also { it.applyStyle(HighlightStyle(fill = fill)) }

    /** 长按 → 吸附 → 换算为不含端草稿（等价于 InkSelectionHost.beginAt 的三步）。 */
    private fun selectAt(
        bodyOffset: Int,
        level: InkSelectionLevel = InkSelectionLevel.WORD,
        selectParagraph: Boolean = false,
    ): InkSelectionDraft? {
        val raw = InkSelectionCore.snap(
            glyphs = InkSelectionSource.glyphsOf(page(), stream),
            bodyText = stream.bodyText,
            hitOffset = bodyOffset,
            level = level,
            selectParagraph = selectParagraph,
        ) ?: return null
        return InkSelectionSource.toExclusive(raw, stream.bodyText)
    }

    @Test
    fun `长按字位出选词草稿且摘录取正文原文`() {
        // 长按引擎流 7（正文 5「时」）
        assertEquals(5, stream.bodyIndexOf(7))
        val draft = selectAt(5, InkSelectionLevel.GLYPH)
        requireNotNull(draft)
        assertEquals(5, draft.start.offset)
        assertEquals(6, draft.end.offset)
        assertEquals("时", draft.selectedText)
        assertEquals(1, draft.length)
        assertTrue(InkSelectionCore.canCreateHighlight(draft))
    }

    @Test
    fun `整段吸附覆盖段首尾且不吞换行`() {
        val draft = selectAt(2, InkSelectionLevel.WORD, selectParagraph = true)
        requireNotNull(draft)
        assertEquals(InkSelectionLevel.PARAGRAPH, draft.level)
        assertEquals(0, draft.start.offset)
        assertEquals(4, draft.end.offset)
        assertEquals("子曰学而", draft.selectedText)
        assertFalse(draft.selectedText.contains('\n'))
    }

    @Test
    fun `拖终点跨段摘录带换行`() {
        val draft = selectAt(0, InkSelectionLevel.PARAGRAPH, selectParagraph = true)
        requireNotNull(draft)
        val dragged = InkSelectionCore.dragEnd(
            glyphs = InkSelectionSource.glyphsOf(page(), stream),
            bodyText = stream.bodyText,
            draft = InkSelectionSource.toInclusive(draft),
            newOffset = 7,
        )
        requireNotNull(dragged)
        val exclusive = InkSelectionSource.toExclusive(dragged, stream.bodyText)
        assertEquals(0, exclusive.start.offset)
        assertEquals(7, exclusive.end.offset)
        assertEquals("子曰学而\n时习", exclusive.selectedText)
        assertTrue(exclusive.selectedText.contains('\n'))
    }

    @Test
    fun `含端与不含端换算往返且字数等于摘录长度`() {
        val raw = InkSelectionCore.snap(
            glyphs = InkSelectionSource.glyphsOf(page(), stream),
            bodyText = stream.bodyText,
            hitOffset = 5,
            level = InkSelectionLevel.GLYPH,
            selectParagraph = false,
        )
        requireNotNull(raw)
        // 口径依据：《行为规格-选中段来源.md》§3 —— 选区 [start, end) 不含端，
        // InkSelectionModel.length = end - start。核心件本版 end 已是末字后一位（开区间右端），
        // 单字选区 length=1、摘录 "时"；toExclusive 只夹取，end 保持 6；toInclusive 回到含端末字 5。
        assertEquals(6, raw.end.offset)
        assertEquals(1, raw.length)
        assertEquals("时", raw.selectedText)
        val exclusive = InkSelectionSource.toExclusive(raw, stream.bodyText)
        assertEquals(6, exclusive.end.offset)
        assertEquals(exclusive.end.offset - exclusive.start.offset, exclusive.selectedText.length)
        // 再转回核心件含端入参，端回到末字下标 5
        assertEquals(5, InkSelectionSource.toInclusive(exclusive).end.offset)
    }

    @Test
    fun `草稿落成高亮实体且章内位置含标题长度`() {
        val draft = InkSelectionDraft(
            start = InkSelectionAnchor(0, 0),
            end = InkSelectionAnchor(4, 0),
            level = InkSelectionLevel.PARAGRAPH,
            selectedText = "子曰学而",
        )
        val created = InkHighlightCore.buildDraftHighlight(
            bookUrl = "book-1",
            bookName = "书",
            bookAuthor = "人",
            chapterUrl = "chapter-1",
            chapterIndex = 0,
            chapterName = "第一章",
            draft = draft,
            titleLength = titleLength,
            style = HighlightStyle(fill = fill),
            existing = emptyList(),
        )
        requireNotNull(created)
        assertEquals(titleLength, created.chapterPos)
        assertEquals(titleLength + 4, created.chapterPosEnd)
        assertEquals(titleLength, created.layoutTitleLength)
        assertEquals("子曰学而", created.bookText)
        // 布局位置 ↔ 正文位置 往返一致（高亮回锚口径）
        assertEquals(0, created.bodyStart(titleLength))
        assertEquals(4, created.bodyEnd(titleLength))
    }

    @Test
    fun `落库高亮回锚到同一正文区间并出渲染带`() {
        val stored = highlight("子曰学而", 0, 4)
        val hits = InkHighlightCore.anchorHighlights(
            highlights = listOf(stored),
            bodyText = bodyText,
            titleLength = titleLength,
        )
        assertEquals(1, hits.size)
        assertEquals(0, hits.first().anchor.start)
        assertEquals(4, hits.first().anchor.end)
        val bands = InkHighlightRenderCore.mergeRuns(
            InkHighlightRenderCore.bandsForPage(hits, pageStart = 0, pageEnd = 8),
        )
        assertEquals(1, bands.size)
        assertEquals(0, bands.first().startOffset)
        assertEquals(4, bands.first().endOffset)
        assertEquals(fill, bands.first().style.fill)
    }

    @Test
    fun `同锚点重复确认复用既有记录不重复插入`() {
        val stored = highlight("时习", 5, 7)
        val hits = InkHighlightCore.anchorHighlights(listOf(stored), bodyText, titleLength)
        val draft = InkSelectionDraft(
            start = InkSelectionAnchor(5, 0),
            end = InkSelectionAnchor(7, 0),
            level = InkSelectionLevel.PARAGRAPH,
            selectedText = "时习",
        )
        val created = InkHighlightCore.buildDraftHighlight(
            bookUrl = "book-1",
            bookName = "书",
            bookAuthor = "人",
            chapterUrl = "chapter-1",
            chapterIndex = 0,
            chapterName = "第一章",
            draft = draft,
            titleLength = titleLength,
            style = HighlightStyle(fill = 0x80AED581.toInt()),
            existing = hits,
        )
        assertSame(stored, created)
    }

    @Test
    fun `纯换行选区与非正区间一律拒绝落库`() {
        val blankDraft = InkSelectionDraft(
            start = InkSelectionAnchor(4, 0),
            end = InkSelectionAnchor(5, 0),
            level = InkSelectionLevel.GLYPH,
            selectedText = "\n",
        )
        assertFalse(InkSelectionCore.canCreateHighlight(blankDraft))
        assertNull(
            InkHighlightCore.buildDraftHighlight(
                bookUrl = "book-1",
                bookName = "书",
                bookAuthor = "人",
                chapterUrl = "chapter-1",
                chapterIndex = 0,
                chapterName = "第一章",
                draft = blankDraft,
                titleLength = titleLength,
                style = HighlightStyle(),
                existing = emptyList(),
            ),
        )
    }

    @Test
    fun `标题长度未知时拒绝落库`() {
        val draft = InkSelectionDraft(
            start = InkSelectionAnchor(0, 0),
            end = InkSelectionAnchor(2, 0),
            level = InkSelectionLevel.WORD,
            selectedText = "子曰",
        )
        assertNull(
            InkHighlightCore.buildDraftHighlight(
                bookUrl = "book-1",
                bookName = "书",
                bookAuthor = "人",
                chapterUrl = "chapter-1",
                chapterIndex = 0,
                chapterName = "第一章",
                draft = draft,
                titleLength = -1,
                style = HighlightStyle(),
                existing = emptyList(),
            ),
        )
    }

    @Test
    fun `别章摘录必须由宿主按章过滤后才参与锚点`() {
        val other = highlight("子曰", 0, 2).copy(chapterUrl = "chapter-2")
        // 不过滤：`reanchor` 只看文本，会把别章摘录误锚到本章同文处（N05 断点证据）
        assertEquals(1, InkHighlightCore.anchorHighlights(listOf(other), bodyText, titleLength).size)
        // 宿主按 chapterUrl 过滤后（InkSelectionHost.chapterScopedHighlights），别章摘录不参与本章
        val scoped = listOf(other).filter { it.chapterUrl == "chapter-1" }
        assertTrue(InkHighlightCore.anchorHighlights(scoped, bodyText, titleLength).isEmpty())
    }

    @Test
    fun `点按命中已有高亮返回实体`() {
        val stored = highlight("时习", 5, 7)
        val hits = InkHighlightCore.anchorHighlights(listOf(stored), bodyText, titleLength)
        assertNotNull(InkHighlightCore.hitAt(hits, 6))
        assertNull(InkHighlightCore.hitAt(hits, 3))
    }
}
