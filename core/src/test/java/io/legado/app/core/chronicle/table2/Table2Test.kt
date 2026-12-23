package io.legado.app.core.chronicle.table2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行对齐 / 多键排序 / 表格统计内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按列宽补齐、超宽保留全文标 overflow 不截断、
 * 主键升降序与同键回落、空值恒排末位（降序亦然）、行长均值按行摊。每条用例标注红点。
 */
class Table2Test {

    @Test
    fun `按列宽补齐空格`() {
        // 红点：补宽方向反了或补齐长度不足，单元格断言会红。
        val row = Row.align(listOf("李白", "杜甫"), listOf(4, 4))
        assertEquals(listOf("李白  ", "杜甫  "), row.cells)
        assertFalse(row.overflow)
    }

    @Test
    fun `超宽标 overflow 且不截断`() {
        // 红点：超宽被截短、或 overflow 漏标，文本 / 标记断言会红。
        val row = Row.align(listOf("白居易"), listOf(2))
        assertEquals(listOf("白居易"), row.cells)
        assertTrue(row.overflow)
    }

    @Test
    fun `单列超宽整行标 overflow`() {
        // 红点：多列中仅一列超宽时漏标，overflow 断言会红。
        val row = Row.align(listOf("短", "超宽了"), listOf(2, 2))
        assertTrue(row.overflow)
        assertEquals("超宽了", row.cells[1])
    }

    @Test
    fun `主键升序排列`() {
        // 红点：升序方向反了，序列断言会红。
        val rows = listOf(mapOf("name" to "b"), mapOf("name" to "a"), mapOf("name" to "c"))
        val sorted = RowOrder.sort(rows, listOf(KeySpec("name")))
        assertEquals(listOf("a", "b", "c"), sorted.map { it["name"] })
    }

    @Test
    fun `主键降序排列`() {
        // 红点：降序未翻转比较结果，序列断言会红。
        val rows = listOf(mapOf("name" to "b"), mapOf("name" to "a"), mapOf("name" to "c"))
        val sorted = RowOrder.sort(rows, listOf(KeySpec("name", descending = true)))
        assertEquals(listOf("c", "b", "a"), sorted.map { it["name"] })
    }

    @Test
    fun `同键回落次序键`() {
        // 红点：主键相同时未交次一键，组内顺序断言会红。
        val rows = listOf(
            mapOf("group" to "g1", "name" to "x"),
            mapOf("group" to "g2", "name" to "y"),
            mapOf("group" to "g1", "name" to "a"),
        )
        val keys = listOf(KeySpec("group"), KeySpec("name"))
        val sorted = RowOrder.sort(rows, keys)
        assertEquals(listOf("g1", "g1", "g2"), sorted.map { it["group"] })
        assertEquals(listOf("a", "x", "y"), sorted.map { it["name"] })
    }

    @Test
    fun `空值一律排末位`() {
        // 红点：null / 空白串混进非空段，末位断言会红。
        val rows = listOf(
            mapOf("name" to null),
            mapOf("name" to "b"),
            mapOf("name" to " "),
            mapOf("name" to "a"),
        )
        val sorted = RowOrder.sort(rows, listOf(KeySpec("name")))
        assertEquals(listOf("a", "b"), sorted.take(2).map { it["name"] })
        assertTrue(sorted.drop(2).all { it["name"].isNullOrBlank() })
    }

    @Test
    fun `降序时空值仍在末位`() {
        // 红点：降序把空值翻到最前，末位断言会红。
        val rows = listOf(
            mapOf("name" to null),
            mapOf("name" to "b"),
            mapOf("name" to "a"),
        )
        val sorted = RowOrder.sort(rows, listOf(KeySpec("name", descending = true)))
        assertEquals(listOf("b", "a"), sorted.take(2).map { it["name"] })
        assertTrue(sorted.last()["name"].isNullOrBlank())
    }

    @Test
    fun `统计行数 overflow 空值与平均行长`() {
        // 红点：overflow / 空值漏记，或均值按单元格摊，计数 / 均值断言会红。
        val recorder = TableRowStatsRecorder()
        recorder.record(Row.align(listOf("甲", "乙"), listOf(2, 2)))
        recorder.record(Row.align(listOf("白居易", ""), listOf(3, 3)))
        recorder.record(Row.align(listOf("欧阳修"), listOf(2)))
        val stats = recorder.snapshot()
        assertEquals(3, stats.rowCount)
        assertEquals(1, stats.overflowCount)
        assertEquals(1, stats.nullCount)
        assertEquals(10.0 / 3.0, stats.avgRowLen, 1e-9)
    }

    @Test
    fun `表格统计空基线归零`() {
        // 红点：Empty 任一项非零，下游拆字段会拿到脏基线。
        assertEquals(0, TableRowStats.Empty.rowCount)
        assertEquals(0, TableRowStats.Empty.overflowCount)
        assertEquals(0, TableRowStats.Empty.nullCount)
        assertEquals(0.0, TableRowStats.Empty.avgRowLen, 1e-9)
    }

    @Test
    fun `列宽缺省按零不补宽不误判超宽`() {
        // 红点：缺省宽度被当成 0 宽超宽，或反向补齐，断言会红。
        val row = Row.align(listOf("A"), emptyList())
        assertEquals(listOf("A"), row.cells)
        assertFalse(row.overflow)
    }

    @Test
    fun `空单元格计入空值数`() {
        // 红点：空白串未计为空值，nullCount 断言会红。
        val recorder = TableRowStatsRecorder()
        recorder.record(Row.align(listOf(""), listOf(3)))
        val stats = recorder.snapshot()
        assertEquals(1, stats.rowCount)
        assertEquals(1, stats.nullCount)
        assertEquals(0.0, stats.avgRowLen, 1e-9)
    }
}
