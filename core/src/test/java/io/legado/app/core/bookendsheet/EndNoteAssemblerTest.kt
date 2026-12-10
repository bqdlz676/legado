package io.legado.app.core.bookendsheet

import io.legado.app.core.bookendsheet.endnote.ChapterSlice
import io.legado.app.core.bookendsheet.endnote.EndNoteAssembler
import io.legado.app.core.bookendsheet.endnote.EndNoteBlankGuard
import io.legado.app.core.bookendsheet.endnote.EndNoteSection
import io.legado.app.core.bookendsheet.endnote.EndNoteTocLink
import io.legado.app.core.bookendsheet.endnote.TocAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EndNoteAssemblerTest {

    private fun slice(index: Int, title: String, text: String, endOffset: Int = 0) =
        ChapterSlice(index, title, text, endOffset)

    @Test
    fun `空章被跳过且标题回退`() {
        val chapters = listOf(
            slice(0, "   ", "\n\n  \n", 10),
            slice(1, "", "第一行\n第二行", 42)
        )
        val report = EndNoteAssembler.assembleReport("b1", chapters, 1000L)
        assertEquals(1, report.sections.size) // 全空白章不计入输出
        assertEquals(1, report.blankCount) // 空白章计入 blank 统计
        assertEquals("第2章", report.sections[0].title) // title 空白回退「第N章」，N 为 1 起章号
        assertEquals(42, report.sections[0].anchorOffset) // 锚点偏移沿用切片 endOffset
    }

    @Test
    fun `按 index 升序聚合`() {
        val chapters = listOf(
            slice(2, "丙", "丙行"),
            slice(0, "甲", "甲行"),
            slice(1, "乙", "乙行")
        )
        val sections = EndNoteAssembler.assemble("b1", chapters, 1L)
        assertEquals(listOf("甲行", "乙行", "丙行"), sections.map { it.lines.first() })
        assertEquals(listOf(0, 1, 2), sections.map { it.chapterIndex })
    }

    @Test
    fun `每章最多四十行超出截断`() {
        val text = (1..50).joinToString("\n") { "行$it" }
        val report = EndNoteAssembler.assembleReport("b1", listOf(slice(0, "长章", text)), 2L)
        assertEquals(40, report.sections[0].lines.size) // 40 行上限截断
        assertEquals("行1", report.sections[0].lines.first())
        assertEquals("行40", report.sections[0].lines.last())
    }

    @Test
    fun `同章重复行只留首现并计 dup`() {
        val text = "甲\n乙\n甲\n乙\n丙"
        val report = EndNoteAssembler.assembleReport("b1", listOf(slice(0, "重章", text)), 3L)
        assertEquals(listOf("甲", "乙", "丙"), report.sections[0].lines)
        assertEquals(2, report.dupCount) // 两个重复件计入 dup
    }

    @Test
    fun `连续空行折叠为段界`() {
        val text = "甲\n\n\n乙"
        val report = EndNoteAssembler.assembleReport("b1", listOf(slice(0, "段章", text)), 4L)
        val blanks = report.sections[0].lines.count { it.isEmpty() }
        assertEquals(1, blanks) // 连续三行空行折叠为一段界空行
    }

    @Test
    fun `空列表返回空区`() {
        val sections = EndNoteAssembler.assemble("b1", emptyList(), 5L)
        assertTrue(sections.isEmpty())
    }

    @Test
    fun `toc 链接就近匹配与 orphan 留痕`() {
        val sections = listOf(
            EndNoteSection("s1", "b1", 0, "甲", listOf("x"), 15),
            EndNoteSection("s2", "b1", 1, "乙", listOf("y"), 5)
        )
        val anchors = listOf(TocAnchor(0, "卷一", 10), TocAnchor(1, "卷二", 20))
        val (notes, orphan) = EndNoteTocLink.link(sections, anchors)
        assertEquals(2, notes.size) // 失配条目不丢弃
        assertEquals(0, notes[0].anchorIndex) // 偏移 15 落在锚点 10 与 20 之间，取不超限的最近锚点 0
        assertEquals(1, orphan) // 偏移 5 无锚点可配，计 orphan
        assertEquals(EndNoteTocLink.ORPHAN_ANCHOR_INDEX, notes[1].anchorIndex)
    }

    @Test
    fun `空白守护剔除空条目并留原因`() {
        val sections = listOf(
            EndNoteSection("a", "b1", 0, "有", listOf("有效行"), 0),
            EndNoteSection("b", "b1", 1, "空", listOf(""), 0)
        )
        val result = EndNoteBlankGuard.guard(sections)
        assertEquals(1, result.kept.size)
        assertEquals(listOf("b"), result.dropped)
        assertTrue(result.reasonBySection.containsKey("b"))
    }
}
