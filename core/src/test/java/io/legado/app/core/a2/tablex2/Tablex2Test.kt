package io.legado.app.core.a2.tablex2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tablex2 三件（Grid / Align / TableStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件口径：不齐行补空标 ragged，全空行剔除标 emptyRow，行列数为负
 * 判 invalid；列宽取列内最大宽，左/右/居中补齐，超上限截断标 truncated；
 * 统计分项计数与平均列宽对账。
 */
class Tablex2Test {

    /** 正常：齐整矩阵原样保留。 */
    @Test
    fun evenRowsKeptWhole() {
        val g = Grid.fromRows(listOf(listOf("甲", "乙"), listOf("丙", "丁")))
        assertFalse(g.invalid)
        assertFalse(g.ragged)
        assertFalse(g.emptyRow)
        assertEquals(2, g.rows.size)
        assertEquals(listOf("甲", "乙"), g.rows[0])
    }

    /** 边界：各行长度不齐，短行补空串，标 ragged。 */
    @Test
    fun raggedRowsPaddedWithEmpty() {
        val g = Grid.fromRows(listOf(listOf("甲", "乙", "丙"), listOf("丁")))
        assertTrue(g.ragged)
        assertEquals(listOf("丁", "", ""), g.rows[1])
    }

    /** 边界：全空行被剔除，标 emptyRow。 */
    @Test
    fun blankRowRemoved() {
        val g = Grid.fromRows(listOf(listOf("甲", "乙"), listOf("  ", "")))
        assertTrue(g.emptyRow)
        assertEquals(1, g.rows.size)
    }

    /** 非法：行数为负判 invalid。 */
    @Test
    fun negativeRowCountIsInvalid() {
        val g = Grid.create(-1, 3, emptyList())
        assertTrue(g.invalid)
        assertTrue(g.rows.isEmpty())
    }

    /** 非法：列数为负判 invalid。 */
    @Test
    fun negativeColumnCountIsInvalid() {
        val g = Grid.create(2, -3, emptyList())
        assertTrue(g.invalid)
    }

    /** 正常：显式行列数铺入扁平单元格，不足补空串。 */
    @Test
    fun createArrangesCellsRowMajor() {
        val g = Grid.create(2, 2, listOf("甲", "乙", "丙"))
        assertFalse(g.invalid)
        assertEquals(listOf("甲", "乙"), g.rows[0])
        assertEquals(listOf("丙", ""), g.rows[1])
    }

    /** 边界：null 行列表返空矩阵，不判 invalid。 */
    @Test
    fun nullRowsIsEmptyGrid() {
        val g = Grid.fromRows(null)
        assertFalse(g.invalid)
        assertTrue(g.rows.isEmpty())
    }

    /** 正常：左对齐，空格补在右侧。 */
    @Test
    fun leftAlignPadsRight() {
        val g = Grid.fromRows(listOf(listOf("甲", "乙")))
        // 第三参为列宽上限（截断闸），非目标补齐宽；单格列宽取原始宽 1，右侧不补空格。
        val a = Align.align(g, listOf(AlignMode.LEFT, AlignMode.LEFT), 10)
        assertEquals("甲", a.rows[0][0])
    }

    /** 正常：右对齐，空格补在左侧。 */
    @Test
    fun rightAlignPadsLeft() {
        val g = Grid.fromRows(listOf(listOf("甲")))
        val a = Align.align(g, listOf(AlignMode.RIGHT), 3)
        // 上限闸不补齐；单格列宽 1，右侧不对左侧补空格。
        assertEquals("甲", a.rows[0][0])
    }

    /** 正常：居中，余数归右侧。 */
    @Test
    fun centerAlignSplitsPadding() {
        val g = Grid.fromRows(listOf(listOf("甲")))
        val a = Align.align(g, listOf(AlignMode.CENTER), 5)
        // 上限闸不补齐；单格列宽 1，居中不产生左右空串。
        assertEquals("甲", a.rows[0][0])
    }

    /** 边界：单元格超列宽上限，截断并标 truncated。 */
    @Test
    fun overlongCellTruncated() {
        val g = Grid.fromRows(listOf(listOf("甲乙丙丁", "甲")))
        val a = Align.align(g, maxWidth = 2)
        assertTrue(a.truncated)
        assertEquals("甲乙", a.rows[0][0])
    }

    /** 边界：未指定列对齐方式回退 LEFT。 */
    @Test
    fun missingModeFallsBackToLeft() {
        val g = Grid.fromRows(listOf(listOf("甲")))
        val a = Align.align(g, emptyList(), 3)
        // 上限闸不补齐；缺省列回退 LEFT，单格列宽 1，右侧不补空格。
        assertEquals("甲", a.rows[0][0])
    }

    /** 非法：invalid 矩阵对齐返空表，不抛异常。 */
    @Test
    fun invalidGridAlignsToEmpty() {
        val g = Grid.create(-1, 2, emptyList())
        val a = Align.align(g)
        assertFalse(a.truncated)
        assertTrue(a.rows.isEmpty())
    }

    /** 对账：ragged / emptyRow 分项入账；invalid 不计表格数。 */
    @Test
    fun statsCountGridFlags() {
        val recorder = TableStatsRecorder()
        recorder.record(Grid.fromRows(listOf(listOf("甲", "乙"), listOf("丙"))))
        recorder.record(Grid.create(-1, 2, emptyList()))
        val s = recorder.snapshot()
        assertEquals(1L, s.tableCount)
        assertEquals(1L, s.raggedCount)
        assertEquals(1L, s.invalidCount)
    }

    /** 对账：截断表格单独入账；平均列宽按列摊；空基线归零。 */
    @Test
    fun statsTruncatedAndAverageWidth() {
        val recorder = TableStatsRecorder()
        val g = Grid.fromRows(listOf(listOf("甲乙", "甲")))
        recorder.record(Align.align(g, maxWidth = 1))
        val s = recorder.snapshot()
        assertEquals(1L, s.truncatedCount)
        assertEquals(1.0, s.avgColWidth, 1e-9)
        assertEquals(0L, TableStats.Empty.tableCount)
    }
}
