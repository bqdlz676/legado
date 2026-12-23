package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图片注释裁决单测（对账 I-4）。
 *
 * 覆盖：归一去空白、空批注合法、超长截断、空 src 不可落库、草稿构造兜底。
 */
class InkImageNoteTest {

    @Test
    fun `批注归一去首尾空白 空批注归一为空串`() {
        assertEquals("古人以月寄怀", InkImageNoteCore.normalizeNote("  古人以月寄怀  "))
        assertEquals("", InkImageNoteCore.normalizeNote("   "))
        assertEquals("", InkImageNoteCore.normalizeNote(null))
    }

    @Test
    fun `摘录超长截断补省略号 空白落空串`() {
        val long = "一".repeat(InkImageNoteCore.EXCERPT_MAX + 10)
        val excerpt = InkImageNoteCore.excerpt(long)
        assertTrue(excerpt.endsWith("…"))
        assertEquals(InkImageNoteCore.EXCERPT_MAX, excerpt.length)

        assertEquals("", InkImageNoteCore.excerpt("  "))
        assertEquals("", InkImageNoteCore.excerpt(null))
    }

    @Test
    fun `src 空白不可落库 批注可空`() {
        assertFalse(InkImageNoteCore.canSave(src = "", note = "批注"))
        assertFalse(InkImageNoteCore.canSave(src = "   ", note = ""))
        assertTrue(InkImageNoteCore.canSave(src = "img.png", note = ""))
        assertTrue(InkImageNoteCore.canSave(src = "img.png", note = "  批注  "))
    }

    @Test
    fun `草稿构造 src 空白返回 null 否则回填归一批注`() {
        assertNull(InkImageNoteCore.draft(src = "  ", rawNote = "批注"))
        val draft = InkImageNoteCore.draft(src = "img.png", rawNote = "  山月图  ")
        assertEquals("img.png", draft?.src)
        assertEquals("山月图", draft?.note)
    }
}
