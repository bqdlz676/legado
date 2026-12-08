// CiteFormatterTest: 覆盖三风格串格式、超 3 人省略、年缺失兜底与校验缺失码；仅用 JUnit 基础断言
package io.legado.app.core.citeformat

import io.legado.app.core.citeformat.model.CiteAuthor
import io.legado.app.core.citeformat.model.CiteDate
import io.legado.app.core.citeformat.model.CiteValidator
import io.legado.app.core.citeformat.model.CiteWork
import io.legado.app.core.citeformat.style.CiteFormatter
import io.legado.app.core.citeformat.style.CiteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CiteFormatterTest {

    private fun work(
        title: String = "春秋",
        authors: List<CiteAuthor> = listOf(CiteAuthor("Smith", "John")),
        publisher: String = "古籍社",
        year: Int = 2020,
        url: String = "",
        accessed: CiteDate? = null
    ) = CiteWork(title, authors, publisher, year, url, accessed)

    @Test
    fun `GB 著录串含姓氏`() {
        val s = CiteFormatter.format(work(), CiteStyle.GB)
        assertTrue(s, s.contains("Smith"))
    }

    @Test
    fun `GB 著录串含名字`() {
        val s = CiteFormatter.format(work(), CiteStyle.GB)
        assertTrue(s, s.contains("John"))
    }

    @Test
    fun `GB 标注文献类型 M`() {
        val s = CiteFormatter.format(work(), CiteStyle.GB)
        assertTrue(s, s.contains("[M]"))
    }

    @Test
    fun `GB 含出版者与年份`() {
        val s = CiteFormatter.format(work(), CiteStyle.GB)
        assertTrue(s, s.contains("古籍社, 2020."))
    }

    @Test
    fun `APA 年份置于括号`() {
        val s = CiteFormatter.format(work(), CiteStyle.APA)
        assertTrue(s, s.contains("(2020)"))
    }

    @Test
    fun `APA 含题名`() {
        val s = CiteFormatter.format(work(), CiteStyle.APA)
        assertTrue(s, s.contains("春秋"))
    }

    @Test
    fun `MLA 含出版者与年份`() {
        val s = CiteFormatter.format(work(), CiteStyle.MLA)
        assertTrue(s, s.contains("古籍社, 2020."))
    }

    @Test
    fun `GB 超三人省略为等且不列第四人`() {
        val four = listOf(
            CiteAuthor("Smith", "John"),
            CiteAuthor("Doe", "Jane"),
            CiteAuthor("Wang", "Wei"),
            CiteAuthor("Lee", "Ann")
        )
        val s = CiteFormatter.format(work(authors = four), CiteStyle.GB)
        assertTrue(s, s.contains("等"))
        assertFalse(s, s.contains("Lee"))
    }

    @Test
    fun `APA 超三人省略为 et al`() {
        val four = listOf(
            CiteAuthor("Smith", "John"),
            CiteAuthor("Doe", "Jane"),
            CiteAuthor("Wang", "Wei"),
            CiteAuthor("Lee", "Ann")
        )
        val s = CiteFormatter.format(work(authors = four), CiteStyle.APA)
        assertTrue(s, s.contains("et al."))
    }

    @Test
    fun `MLA 超三人省略为 et al`() {
        val four = listOf(
            CiteAuthor("Smith", "John"),
            CiteAuthor("Doe", "Jane"),
            CiteAuthor("Wang", "Wei"),
            CiteAuthor("Lee", "Ann")
        )
        val s = CiteFormatter.format(work(authors = four), CiteStyle.MLA)
        assertTrue(s, s.contains("et al."))
    }

    @Test
    fun `年缺失输出出版年不详占位`() {
        val s = CiteFormatter.format(work(year = 0), CiteStyle.GB)
        assertTrue(s, s.contains("[出版年不详]"))
    }

    @Test
    fun `校验题名为空返回 TITLE`() {
        assertEquals(listOf("TITLE"), CiteValidator.check(work(title = "  ")))
    }

    @Test
    fun `校验著者为空返回 AUTHOR`() {
        assertEquals(listOf("AUTHOR"), CiteValidator.check(work(authors = emptyList())))
    }

    @Test
    fun `校验年份为零返回 YEAR`() {
        assertEquals(listOf("YEAR"), CiteValidator.check(work(year = 0)))
    }

    @Test
    fun `校验完整条目返回空清单`() {
        assertEquals(emptyList<String>(), CiteValidator.check(work()))
    }

    @Test
    fun `集体作者 GB 整体输出不拆名`() {
        val org = CiteAuthor("中华书局", "", collective = true)
        val s = CiteFormatter.format(work(authors = listOf(org)), CiteStyle.GB)
        assertTrue(s, s.contains("中华书局"))
        assertFalse(s, s.contains("中华,"))
    }
}
