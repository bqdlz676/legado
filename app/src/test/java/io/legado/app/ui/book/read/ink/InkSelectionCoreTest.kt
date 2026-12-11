package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选区状态机纯 JVM 单测：粒度吸附 / 手柄拖动 / 交叉翻转 / 跨页 / 边界夹取 / 新建门禁 / 锚点换算。
 *
 * 对照《行为规格-选区高亮.md》§3 选区规则、§2 状态机、§7 空态与异常。
 */
class InkSelectionCoreTest {

    private fun slots(
        text: String,
        pageIndex: Int = 0,
        paragraphStart: Int = 0,
        paragraphEnd: Int = text.length,
    ): List<InkGlyphSlot> = text.mapIndexed { index, char ->
        InkGlyphSlot(
            offset = index,
            pageIndex = pageIndex,
            paragraphStart = paragraphStart,
            paragraphEnd = paragraphEnd,
            char = char,
        )
    }

    @Test
    fun `空字位表夹取与选词均落空`() {
        assertNull(InkSelectionCore.clampAnchor(emptyList(), 0))
        assertNull(
            InkSelectionCore.snap(
                glyphs = emptyList(),
                bodyText = "",
                hitOffset = 0,
                level = InkSelectionLevel.WORD,
                selectParagraph = false,
            ),
        )
    }

    @Test
    fun `单字选区只含落点字`() {
        val text = "你好世界"
        val draft = InkSelectionCore.snap(
            glyphs = slots(text),
            bodyText = text,
            hitOffset = 1,
            level = InkSelectionLevel.GLYPH,
            selectParagraph = false,
        )
        requireNotNull(draft)
        assertEquals(1, draft.start.offset)
        assertEquals(2, draft.end.offset)
        assertEquals("好", draft.selectedText)
        assertEquals(1, draft.length)
    }

    @Test
    fun `英文词边界吸附整词`() {
        val text = "hello world"
        val draft = InkSelectionCore.snap(
            glyphs = slots(text),
            bodyText = text,
            hitOffset = 1,
            level = InkSelectionLevel.WORD,
            selectParagraph = false,
        )
        requireNotNull(draft)
        assertEquals(0, draft.start.offset)
        assertEquals(5, draft.end.offset)
        assertEquals("hello", draft.selectedText)
    }

    @Test
    fun `整段选区覆盖段首尾`() {
        val text = "第一段第二句"
        val draft = InkSelectionCore.snap(
            glyphs = slots(text, paragraphStart = 0, paragraphEnd = text.length),
            bodyText = text,
            hitOffset = 3,
            level = InkSelectionLevel.PARAGRAPH,
            selectParagraph = false,
        )
        requireNotNull(draft)
        assertEquals(0, draft.start.offset)
        assertEquals(text.length, draft.end.offset)
        assertEquals(text, draft.selectedText)
    }

    @Test
    fun `整段偏好把词级吸附升级为段级`() {
        val text = "段落内容"
        val draft = InkSelectionCore.snap(
            glyphs = slots(text, paragraphStart = 0, paragraphEnd = text.length),
            bodyText = text,
            hitOffset = 2,
            level = InkSelectionLevel.WORD,
            selectParagraph = true,
        )
        requireNotNull(draft)
        assertEquals(InkSelectionLevel.PARAGRAPH, draft.level)
        assertEquals(0, draft.start.offset)
        assertEquals(text.length, draft.end.offset)
    }

    @Test
    fun `拖起点前移起点跟随`() {
        val text = "abcdefgh"
        val initial = InkSelectionCore.snap(
            glyphs = slots(text),
            bodyText = text,
            hitOffset = 5,
            level = InkSelectionLevel.GLYPH,
            selectParagraph = false,
        )
        requireNotNull(initial)
        val next = InkSelectionCore.dragStart(slots(text), text, initial, 2)
        requireNotNull(next)
        assertEquals(2, next.start.offset)
        // 起点跟随、终点不动：snap(hit=5) 得 [5,6)，拖起点到 2 后为 [2,6)（摘录 "cdef"），
        // 故 end 的开区间右端是 6。原值 5 是旧「末字含端」漂移口径的残留。
        assertEquals(6, next.end.offset)
        assertFalse(next.flipped)
    }

    @Test
    fun `拖终点后移终点跟随`() {
        val text = "abcdefgh"
        val initial = InkSelectionCore.snap(
            glyphs = slots(text),
            bodyText = text,
            hitOffset = 2,
            level = InkSelectionLevel.GLYPH,
            selectParagraph = false,
        )
        requireNotNull(initial)
        val next = InkSelectionCore.dragEnd(slots(text), text, initial, 6)
        requireNotNull(next)
        assertEquals(2, next.start.offset)
        assertEquals(6, next.end.offset)
        assertFalse(next.flipped)
    }

    @Test
    fun `起点越过终点交叉并置翻转标记`() {
        val text = "abcdefgh"
        val initial = InkSelectionCore.snap(
            glyphs = slots(text),
            bodyText = text,
            hitOffset = 3,
            level = InkSelectionLevel.GLYPH,
            selectParagraph = false,
        )
        requireNotNull(initial)
        val next = InkSelectionCore.dragStart(slots(text), text, initial, 6)
        requireNotNull(next)
        assertEquals(4, next.start.offset)
        assertEquals(6, next.end.offset)
        assertTrue(next.flipped)
    }

    @Test
    fun `终点越过起点交叉并置翻转标记`() {
        val text = "abcdefgh"
        val initial = InkSelectionCore.snap(
            glyphs = slots(text),
            bodyText = text,
            hitOffset = 5,
            level = InkSelectionLevel.GLYPH,
            selectParagraph = false,
        )
        requireNotNull(initial)
        val next = InkSelectionCore.dragEnd(slots(text), text, initial, 1)
        requireNotNull(next)
        assertEquals(1, next.start.offset)
        assertEquals(5, next.end.offset)
        assertTrue(next.flipped)
    }

    @Test
    fun `跨页选区起终点分属不同页`() {
        val first = slots("abcd", pageIndex = 0)
        val second = slots("efgh", pageIndex = 1).map { it.copy(offset = it.offset + 4) }
        val combined = first + second
        val draft = InkSelectionCore.snap(
            glyphs = combined,
            bodyText = "abcdefgh",
            hitOffset = 1,
            level = InkSelectionLevel.GLYPH,
            selectParagraph = false,
        )
        requireNotNull(draft)
        val crossed = InkSelectionCore.dragEnd(combined, "abcdefgh", draft, 6)
        requireNotNull(crossed)
        assertTrue(crossed.isCrossPage)
        assertEquals(0, crossed.start.pageIndex)
        assertEquals(1, crossed.end.pageIndex)
    }

    @Test
    fun `越界偏移夹取到最近字位`() {
        val text = "abc"
        val clamped = InkSelectionCore.clampAnchor(slots(text), 99)
        requireNotNull(clamped)
        assertEquals(2, clamped.offset)
        val before = InkSelectionCore.clampAnchor(slots(text), -99)
        requireNotNull(before)
        assertEquals(0, before.offset)
    }

    @Test
    fun `纯换行空白选区禁止新建高亮`() {
        val emptyDraft = InkSelectionDraft(
            start = InkSelectionAnchor(0, 0),
            end = InkSelectionAnchor(2, 0),
            level = InkSelectionLevel.GLYPH,
            selectedText = "\n\n",
        )
        assertFalse(InkSelectionCore.canCreateHighlight(emptyDraft))
        assertFalse(InkSelectionCore.canCreateHighlight(null))
        val textDraft = emptyDraft.copy(selectedText = "句")
        assertTrue(InkSelectionCore.canCreateHighlight(textDraft))
    }

    @Test
    fun `标题长度布局偏移与正文偏移往返换算`() {
        val titleLength = 6
        val bodyOffset = 10
        val layout = InkSelectionCore.toLayoutPosition(bodyOffset, titleLength)
        assertEquals(16, layout)
        assertEquals(bodyOffset, InkSelectionCore.toBodyOffset(layout, titleLength))
        assertEquals(0, InkSelectionCore.toBodyOffset(3, titleLength))
    }

    @Test
    fun `区间相交判定`() {
        assertTrue(InkSelectionCore.rangesIntersects(2, 6, 4, 8))
        assertFalse(InkSelectionCore.rangesIntersects(2, 4, 4, 8))
        assertFalse(InkSelectionCore.rangesIntersects(6, 8, 2, 4))
    }
}
