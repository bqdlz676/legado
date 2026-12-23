package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮 / 笔记区间校验、摘录截断、可落库裁决纯逻辑单测（N01 / N03 / N04）。
 */
class InkHighlightNoteCoreTest {

    @Test
    fun `区间合法起点非负终点大于起点`() {
        assertTrue(InkHighlightNoteCore.isValidRange(0, 1))
        assertTrue(InkHighlightNoteCore.isValidRange(12, 40))
        assertFalse(InkHighlightNoteCore.isValidRange(-1, 5))
        assertFalse(InkHighlightNoteCore.isValidRange(5, 5))
        assertFalse(InkHighlightNoteCore.isValidRange(8, 3))
    }

    @Test
    fun `摘录截断折叠空白空白落空串`() {
        assertEquals("", InkHighlightNoteCore.excerpt(null))
        assertEquals("", InkHighlightNoteCore.excerpt("   "))
        assertEquals("床前明月光", InkHighlightNoteCore.excerpt("床前明月光"))
        assertEquals("a b c", InkHighlightNoteCore.excerpt("a  b\n c"))
        val longText = "一".repeat(60)
        val excerpt = InkHighlightNoteCore.excerpt(longText)
        assertEquals(InkHighlightNoteCore.EXCERPT_MAX, excerpt.length)
        assertTrue(excerpt.endsWith("…"))
    }

    @Test
    fun `可落库裁决区间合法且摘录非空批注可空`() {
        val valid = HighlightDraft(
            chapterIndex = 0,
            chapterPos = 10,
            chapterPosEnd = 30,
            chapterName = "第一回",
            bookText = "示例摘录",
            note = "",
        )
        assertTrue(InkHighlightNoteCore.canSave(valid))

        val badRange = valid.copy(chapterPosEnd = 10)
        assertFalse(InkHighlightNoteCore.canSave(badRange))

        val emptyText = valid.copy(bookText = "   ")
        assertFalse(InkHighlightNoteCore.canSave(emptyText))
    }

    @Test
    fun `批注归一去首尾空白回写快照保留主键`() {
        assertEquals("", InkHighlightNoteCore.normalizeNote("  "))
        assertEquals("备注", InkHighlightNoteCore.normalizeNote(" 备注 "))

        val entry = HighlightNoteEntry(
            time = 1L,
            chapterIndex = 2,
            chapterName = "第三回",
            bookText = "摘录",
            note = "旧批注",
        )
        val updated = InkHighlightNoteCore.withNote(entry, " 新批注 ")
        assertEquals(1L, updated.time)
        assertEquals("新批注", updated.note)
    }
}
