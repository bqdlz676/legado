package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读高亮投影单测（对账 A-1、A-2、A-3、E-7）。
 *
 * 覆盖：空闲清空、暂停不点亮、行内偏移点亮、行首之前整行点亮、越出行不点亮、跨章不一致不回灌。
 */
class InkAloudHighlightTest {

    private fun snapshot(
        isRun: Boolean = true,
        paused: Boolean = false,
        chapterIndex: Int = 1,
        chapterUrl: String = "chapter-1",
        itemId: String = "para-1",
        chapterStart: Int = 10,
    ) = AloudSnapshot(
        isRun = isRun,
        paused = paused,
        chapterIndex = chapterIndex,
        chapterUrl = chapterUrl,
        itemId = itemId,
        chapterStart = chapterStart,
    )

    @Test
    fun `服务未运行 空闲态 高亮清空`() {
        val idle = snapshot(isRun = false, paused = true, chapterStart = -1)
        assertFalse(InkAloudHighlightCore.isActive(idle))
        assertNull(InkAloudHighlightCore.spanForLine(idle, 0, "正文", 0))
        assertFalse(InkAloudHighlightCore.shouldHighlight(idle, 1, "chapter-1", "para-1"))
    }

    @Test
    fun `暂停态 不点亮不回灌`() {
        val paused = snapshot(paused = true)
        assertFalse(InkAloudHighlightCore.isActive(paused))
        assertNull(InkAloudHighlightCore.spanForLine(paused, 0, "正文", 0))
        assertFalse(InkAloudHighlightCore.shouldHighlight(paused, 1, "chapter-1", "para-1"))
    }

    @Test
    fun `朗读偏移落在行内 点亮偏移之后的列`() {
        val snap = snapshot(chapterStart = 13)
        // 行首章偏移 10，行文本长度 6 → 行内区间 [10, 16)；偏移 13 落在行内。
        val span = InkAloudHighlightCore.spanForLine(snap, lineIndex = 2, lineText = "欣然起行", lineChapterStart = 10)
        assertEquals(2, span?.lineIndex)
        assertEquals(3, span?.startOffset)
        assertEquals(4, span?.endOffset)
    }

    @Test
    fun `朗读偏移早于行首 整行点亮`() {
        val snap = snapshot(chapterStart = 4)
        val span = InkAloudHighlightCore.spanForLine(snap, lineIndex = 0, lineText = "月色入户", lineChapterStart = 10)
        assertEquals(0, span?.startOffset)
        assertEquals(4, span?.endOffset)
    }

    @Test
    fun `朗读偏移晚于行尾 本行不点亮`() {
        val snap = snapshot(chapterStart = 30)
        assertNull(InkAloudHighlightCore.spanForLine(snap, 0, "正文", 10))
    }

    @Test
    fun `跨章或段不一致 不回灌高亮`() {
        val snap = snapshot(chapterIndex = 1, chapterUrl = "chapter-1", itemId = "para-1")
        assertTrue(InkAloudHighlightCore.shouldHighlight(snap, 1, "chapter-1", "para-1"))
        assertFalse(InkAloudHighlightCore.shouldHighlight(snap, 2, "chapter-1", "para-1"))
        assertFalse(InkAloudHighlightCore.shouldHighlight(snap, 1, "chapter-2", "para-1"))
        assertFalse(InkAloudHighlightCore.shouldHighlight(snap, 1, "chapter-1", "para-9"))
    }
}
