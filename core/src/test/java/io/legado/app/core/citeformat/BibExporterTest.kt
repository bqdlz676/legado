// BibExporterTest: 覆盖 key 生成、重复后缀、排序稳定、去重计数与集体作者键名
package io.legado.app.core.citeformat

import io.legado.app.core.citeformat.bib.BibBlock
import io.legado.app.core.citeformat.bib.BibDedupe
import io.legado.app.core.citeformat.bib.BibExporter
import io.legado.app.core.citeformat.bib.BibSorter
import io.legado.app.core.citeformat.model.CiteAuthor
import io.legado.app.core.citeformat.model.CiteWork
import io.legado.app.core.citeformat.style.CiteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BibExporterTest {

    private fun work(
        title: String = "春秋",
        authors: List<CiteAuthor> = listOf(CiteAuthor("Smith", "John")),
        publisher: String = "古籍社",
        year: Int = 2020,
        url: String = ""
    ) = CiteWork(title, authors, publisher, year, url, null)

    @Test
    fun `key 为姓氏加年且小写`() {
        val blocks = BibExporter.build(listOf(work(authors = listOf(CiteAuthor("Smith", "John")))), CiteStyle.GB)
        assertEquals("smith2020", blocks.first().key)
    }

    @Test
    fun `重复 key 第二次加 -2 后缀`() {
        val blocks = BibExporter.build(listOf(work(), work()), CiteStyle.GB)
        assertEquals("smith2020", blocks[0].key)
        assertEquals("smith2020-2", blocks[1].key)
    }

    @Test
    fun `重复 key 第三次加 -3 后缀`() {
        val blocks = BibExporter.build(listOf(work(), work(), work()), CiteStyle.GB)
        assertEquals("smith2020-3", blocks[2].key)
    }

    @Test
    fun `每条文献导出一个块`() {
        val blocks = BibExporter.build(listOf(work(title = "甲"), work(title = "乙")), CiteStyle.GB)
        assertEquals(2, blocks.size)
    }

    @Test
    fun `块内著录行含题名`() {
        val blocks = BibExporter.build(listOf(work(title = "春秋")), CiteStyle.GB)
        assertTrue(blocks.first().lines.first(), blocks.first().lines.first().contains("春秋"))
    }

    @Test
    fun `排序按 key 字典序升序`() {
        val blocks = listOf(
            BibBlock("b", CiteStyle.GB, emptyList()),
            BibBlock("a", CiteStyle.GB, emptyList())
        )
        val sorted = BibSorter.sort(blocks)
        assertEquals("a", sorted[0].key)
        assertEquals("b", sorted[1].key)
    }

    @Test
    fun `同 key 排序保持原顺序稳定`() {
        val blocks = listOf(
            BibBlock("same", CiteStyle.GB, listOf("first")),
            BibBlock("same", CiteStyle.GB, listOf("second"))
        )
        val sorted = BibSorter.sort(blocks)
        assertEquals("first", sorted[0].lines.first())
        assertEquals("second", sorted[1].lines.first())
    }

    @Test
    fun `完全重复条目去重计数为一`() {
        val (kept, dup) = BibDedupe.unique(listOf(work(), work()))
        assertEquals(1, kept.size)
        assertEquals(1, dup)
    }

    @Test
    fun `去重保留首现条目`() {
        val first = work(title = "首本")
        val second = work(title = "首本")
        val (kept, _) = BibDedupe.unique(listOf(first, second))
        assertEquals("首本", kept.first().title)
    }

    @Test
    fun `同题名不同年份不去重`() {
        val (kept, dup) = BibDedupe.unique(listOf(work(year = 2019), work(year = 2020)))
        assertEquals(2, kept.size)
        assertEquals(0, dup)
    }

    @Test
    fun `空白与大小写差异视为重复`() {
        val (kept, dup) = BibDedupe.unique(
            listOf(work(title = "  Spring  "), work(title = "spring"))
        )
        assertEquals(1, kept.size)
        assertEquals(1, dup)
    }

    @Test
    fun `集体作者 key 取机构名小写`() {
        val org = CiteAuthor("中华书局", "", collective = true)
        val blocks = BibExporter.build(listOf(work(authors = listOf(org))), CiteStyle.GB)
        assertEquals("中华书局2020", blocks.first().key)
    }

    @Test
    fun `年缺失 key 用 unknown 占位`() {
        val blocks = BibExporter.build(listOf(work(year = 0)), CiteStyle.GB)
        assertEquals("smithunknown", blocks.first().key)
    }

    @Test
    fun `三条完全重复去重计数为二`() {
        val (kept, dup) = BibDedupe.unique(listOf(work(), work(), work()))
        assertEquals(1, kept.size)
        assertEquals(2, dup)
    }
}
