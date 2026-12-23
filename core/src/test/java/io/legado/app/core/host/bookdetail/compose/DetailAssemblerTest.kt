package io.legado.app.core.host.bookdetail.compose

import io.legado.app.core.host.bookdetail.model.BookBrief
import io.legado.app.core.host.bookdetail.model.BookFlags
import io.legado.app.core.host.bookdetail.model.BookMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 组装与折叠单测：缺字段占位、段顺序两档、进度渲染、折叠边界与禁英文省略号。
 */
class DetailAssemblerTest {

    private val assembler = DetailAssembler()
    private val missingBrief = BookBrief(null, null, null, null, null)
    private val missingMeta = BookMeta(null, null, null, null, null)
    private val plainFlags = BookFlags(inShelf = false, hasUpdate = false, finished = false, localCached = false)

    private fun section(sections: List<DetailSection>, title: String) =
        sections.first { it.title == title }

    private fun rowValue(section: DetailSection, label: String) =
        section.rows.first { it.label == label }.value

    @Test
    fun `missing fields still emit six info rows`() {
        val sections = assembler.assemble(missingBrief, missingMeta, plainFlags, null)
        val info = section(sections, DetailSection.TITLE_INFO)
        assertEquals(6, info.rows.size)
    }

    @Test
    fun `missing info rows fall back to unknown placeholder`() {
        val sections = assembler.assemble(missingBrief, missingMeta, plainFlags, null)
        val info = section(sections, DetailSection.TITLE_INFO)
        assertTrue(info.rows.all { it.value == DetailAssembler.UNKNOWN })
    }

    @Test
    fun `blank intro falls back to unknown placeholder`() {
        val sections = assembler.assemble(missingBrief, missingMeta, plainFlags, null)
        assertEquals(DetailAssembler.UNKNOWN, rowValue(section(sections, DetailSection.TITLE_INTRO), "简介"))
    }

    @Test
    fun `null progress still keeps progress section`() {
        val sections = assembler.assemble(missingBrief, missingMeta, plainFlags, null)
        val progress = section(sections, DetailSection.TITLE_PROGRESS)
        assertEquals(3, progress.rows.size)
        assertEquals(DetailAssembler.UNKNOWN, rowValue(progress, "进度"))
        assertEquals(DetailAssembler.UNKNOWN, rowValue(progress, "当前章节"))
    }

    @Test
    fun `intro before progress order places intro first`() {
        val sections = assembler.assemble(
            missingBrief, missingMeta, plainFlags, null, DetailOrder.INTRO_BEFORE_PROGRESS,
        )
        assertEquals(DetailSection.TITLE_INTRO, sections.first().title)
        assertEquals(DetailSection.TITLE_PROGRESS, sections.last().title)
    }

    @Test
    fun `intro after progress order places progress before intro`() {
        val sections = assembler.assemble(
            missingBrief, missingMeta, plainFlags, null, DetailOrder.INTRO_AFTER_PROGRESS,
        )
        val progressIndex = sections.indexOfFirst { it.title == DetailSection.TITLE_PROGRESS }
        val introIndex = sections.indexOfFirst { it.title == DetailSection.TITLE_INTRO }
        assertTrue(progressIndex < introIndex)
    }

    @Test
    fun `percent renders whole number percentage`() {
        val progress = DetailProgress(chapterIndex = 2, chapterCount = 10, percent = 0.5f)
        val sections = assembler.assemble(missingBrief, missingMeta, plainFlags, progress)
        assertEquals("50%", rowValue(section(sections, DetailSection.TITLE_PROGRESS), "进度"))
    }

    @Test
    fun `finished flag renders read finished status`() {
        val finished = plainFlags.copy(finished = true)
        val progress = DetailProgress(chapterIndex = 9, chapterCount = 10, percent = 1f)
        val sections = assembler.assemble(missingBrief, missingMeta, finished, progress)
        assertEquals("已读完", rowValue(section(sections, DetailSection.TITLE_PROGRESS), "阅读状态"))
    }

    @Test
    fun `short intro stays intact without hint`() {
        val result = DetailTruncate.truncate("一段短简介", 10)
        assertEquals("一段短简介", result.text)
        assertFalse(result.truncated)
        assertEquals("", result.hint)
    }

    @Test
    fun `long intro keeps first n chars with expand hint`() {
        val result = DetailTruncate.truncate("一二三四五六七八九十", 4)
        assertEquals("一二三四", result.text)
        assertTrue(result.truncated)
        assertEquals(DetailTruncate.EXPAND_HINT, result.hint)
    }

    @Test
    fun `intro exactly at limit is not truncated`() {
        val result = DetailTruncate.truncate("一二三四", 4)
        assertFalse(result.truncated)
        assertEquals("一二三四", result.text)
    }

    @Test
    fun `null intro yields empty non truncated result`() {
        val result = DetailTruncate.truncate(null, 4)
        assertEquals("", result.text)
        assertFalse(result.truncated)
    }

    @Test
    fun `truncated output carries no english ellipsis`() {
        val result = DetailTruncate.truncate("一二三四五六七八九十", 4)
        assertFalse(result.text.contains("..."))
        assertFalse(result.text.contains("…"))
        assertFalse(result.hint.contains("..."))
    }

    @Test
    fun `populated brief renders word and chapter counts`() {
        val brief = BookBrief("书名", "作者", "cover-key", 120000L, 120)
        val sections = assembler.assemble(brief, missingMeta, plainFlags, null)
        val info = section(sections, DetailSection.TITLE_INFO)
        assertEquals("作者", rowValue(info, "作者"))
        assertEquals("120000 字", rowValue(info, "字数"))
        assertEquals("120 章", rowValue(info, "章数"))
    }

    @Test
    fun `invalid percent falls back to unknown`() {
        val progress = DetailProgress(chapterIndex = 0, chapterCount = 5, percent = 1.5f)
        val sections = assembler.assemble(missingBrief, missingMeta, plainFlags, progress)
        assertEquals(DetailAssembler.UNKNOWN, rowValue(section(sections, DetailSection.TITLE_PROGRESS), "进度"))
    }
}
