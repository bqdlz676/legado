package io.legado.app.ui.book.read.ink

import io.legado.app.data.entities.BookHighlight
import io.legado.app.help.HighlightStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮渲染带纯 JVM 单测：页相交过滤 / 同几何并段 / 异几何保留 / 批注气泡判定。
 *
 * 对照《行为规格-选区高亮.md》§5.2 章节高亮区间与重叠合并、§6 渲染规则。
 */
class InkHighlightRenderCoreTest {

    private fun hit(
        bodyStart: Int,
        bodyEnd: Int,
        style: HighlightStyle = HighlightStyle(fill = 0x80FFF176.toInt()),
        note: String = "",
    ): InkHighlightCore.InkHighlightHit {
        val entity = BookHighlight(
            bookUrl = "book-1",
            chapterUrl = "chapter-1",
            bookName = "书名",
            bookAuthor = "作者",
            chapterIndex = 0,
            chapterPos = bodyStart,
            chapterPosEnd = bodyEnd,
            layoutTitleLength = 0,
            chapterName = "章节名",
            bookText = "x".repeat(bodyEnd - bodyStart),
            note = note,
        )
        entity.applyStyle(style)
        return InkHighlightCore.InkHighlightHit(entity, io.legado.app.help.HighlightAnchor.Anchor(bodyStart, bodyEnd))
    }

    @Test
    fun `页过滤排除页外区间并裁剪到页内`() {
        val hits = listOf(hit(0, 5), hit(10, 15))
        val bands = InkHighlightRenderCore.bandsForPage(hits, pageStart = 4, pageEnd = 12)
        // 旧过滤口径（ContentTextView.kt:1058）：半开区间相交即保留，越界段裁剪到页内；
        // (0,5) 裁为 [4,5)，(10,15) 裁为 [10,12)，两条均入页内渲染带。
        assertEquals(2, bands.size)
        assertEquals(4, bands[0].startOffset)
        assertEquals(5, bands[0].endOffset)
        assertEquals(10, bands[1].startOffset)
        assertEquals(12, bands[1].endOffset)
    }

    @Test
    fun `同几何重叠区间合并为连续段并叠合样式`() {
        val hits = listOf(
            hit(0, 5, HighlightStyle(fill = 0x80FFF176.toInt(), bold = false)),
            hit(3, 8, HighlightStyle(fill = 0x80FFF176.toInt(), bold = true)),
        )
        val bands = InkHighlightRenderCore.mergeRuns(
            InkHighlightRenderCore.bandsForPage(hits, 0, 20),
        )
        assertEquals(1, bands.size)
        assertEquals(0, bands.first().startOffset)
        assertEquals(8, bands.first().endOffset)
        assertTrue(bands.first().style.bold)
    }

    @Test
    fun `不同填充形状不并段保持独立带`() {
        val hits = listOf(
            hit(0, 5, HighlightStyle(fill = 0x80FFF176.toInt(), fillShape = HighlightStyle.FillShape.RECTANGLE)),
            hit(3, 8, HighlightStyle(fill = 0x804FC3F7.toInt(), fillShape = HighlightStyle.FillShape.ROUNDED)),
        )
        val bands = InkHighlightRenderCore.mergeRuns(
            InkHighlightRenderCore.bandsForPage(hits, 0, 20),
        )
        assertEquals(2, bands.size)
    }

    @Test
    fun `相邻同几何区间相接并段`() {
        val hits = listOf(hit(0, 4), hit(4, 8))
        val bands = InkHighlightRenderCore.mergeRuns(
            InkHighlightRenderCore.bandsForPage(hits, 0, 20),
        )
        assertEquals(1, bands.size)
        assertEquals(0, bands.first().startOffset)
        assertEquals(8, bands.first().endOffset)
    }

    @Test
    fun `批注气泡空样式带标记为仅批注`() {
        val hits = listOf(hit(2, 6, HighlightStyle(), note = "备注"))
        val bands = InkHighlightRenderCore.bandsForPage(hits, 0, 20)
        assertTrue(bands.first().isNoteOnly)
        assertEquals("备注", bands.first().note)
        assertFalse(bands.first().style.hasSameFillGeometry(HighlightStyle(fill = 1)))
    }

    @Test
    fun `区间相交判定`() {
        assertTrue(InkHighlightRenderCore.intersects(2, 6, 4, 8))
        assertFalse(InkHighlightRenderCore.intersects(2, 4, 4, 8))
        assertFalse(InkHighlightRenderCore.intersects(6, 8, 2, 4))
    }
}
