package io.legado.app.core.stats.exporttext.csv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * csv 子包单测：表归一、拼装、引号、限额四类。
 * 纯 JVM；只用 org.junit；不读系统钟、不取随机、不接 IO。编译与执行留待云端 CI。
 */
class CsvExportTest {

    // ---- CsvTable 列数归一 ----

    @Test
    fun `列数取表头宽度`() {
        val table = CsvTable.create(listOf("书名", "字数"), listOf(listOf("a", "1")))
        assertEquals(2, table.columns)
    }

    @Test
    fun `短行补空列`() {
        val table = CsvTable.create(listOf("a", "b", "c"), listOf(listOf("x")))
        assertEquals(3, table.rows[0].size)
        assertEquals("", table.rows[0][1])
        assertEquals("", table.rows[0][2])
    }

    @Test
    fun `长行截断并留痕`() {
        val table = CsvTable.create(
            listOf("a", "b"),
            listOf(listOf("x", "y", "z", "w")),
        )
        assertEquals(2, table.rows[0].size)
        assertEquals(2, table.droppedCells)
    }

    // ---- CsvBuild 拼装 ----

    @Test
    fun `行尾统一换行且末行也带换行`() {
        val text = CsvBuild.buildRaw(listOf("k"), listOf(listOf("v")), withBom = false)
        assertTrue(text.endsWith("\n"))
        assertEquals(2, text.count { it == '\n' })
    }

    @Test
    fun `带 BOM 时前置标记`() {
        val text = CsvBuild.buildRaw(listOf("k"), emptyList(), withBom = true)
        assertTrue(text.startsWith("\uFEFF"))
    }

    @Test
    fun `不带 BOM 时无标记`() {
        val text = CsvBuild.buildRaw(listOf("k"), emptyList(), withBom = false)
        assertFalse(text.startsWith("\uFEFF"))
    }

    @Test
    fun `含逗号单元格被转义`() {
        val text = CsvBuild.buildRaw(listOf("标签"), listOf(listOf("a,b")), withBom = false)
        assertTrue(text.contains("\"a,b\""))
    }

    // ---- CsvQuote 整行引号 ----

    @Test
    fun `整行含逗号需包裹`() {
        assertTrue(CsvQuote.needsQuote("a,b"))
        assertFalse(CsvQuote.needsQuote("plain"))
    }

    @Test
    fun `包裹时内部引号翻倍`() {
        assertEquals("\"a \"\"b\"\" c\"", CsvQuote.wrap("a \"b\" c"))
    }

    // ---- CsvLimit 限额 ----

    @Test
    fun `超行数截断并追加说明行`() {
        val table = CsvTable.create(
            listOf("k"),
            (1..5).map { listOf("v$it") },
        )
        val result = CsvLimit.apply(table, maxRows = 2, maxLineChars = 0)
        assertEquals(5, result.originalRows)
        assertEquals(2, result.keptRows)
        assertEquals(3, result.rowsCut)
        assertEquals(true, result.truncated)
        assertTrue(result.table.rows.last().first().startsWith(CsvLimit.NOTICE_PREFIX))
    }

    @Test
    fun `超单行宽度截断计数`() {
        val table = CsvTable.create(
            listOf("k"),
            listOf(listOf("一二三四五六")),
        )
        val result = CsvLimit.apply(table, maxRows = 0, maxLineChars = 4)
        assertEquals(1, result.linesCut)
        assertEquals(true, result.truncated)
        assertEquals("一二", result.table.rows[0][0])
    }

    @Test
    fun `未超限不留截断痕`() {
        val table = CsvTable.create(listOf("k"), listOf(listOf("v")))
        val result = CsvLimit.apply(table, maxRows = 10, maxLineChars = 20)
        assertEquals(false, result.truncated)
        assertEquals(0, result.rowsCut)
        assertEquals(0, result.linesCut)
    }
}
