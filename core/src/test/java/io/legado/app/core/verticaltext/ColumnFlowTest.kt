package io.legado.app.core.verticaltext

import io.legado.app.core.verticaltext.column.ColumnPlan
import io.legado.app.core.verticaltext.flow.ColumnFlow
import io.legado.app.core.verticaltext.flow.FlowQuota
import io.legado.app.core.verticaltext.flow.FlowReporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * flow 子包规则验收：装列换列、不丢字、limit 返回剩余、maxColumns 不限、报告三项。
 */
class ColumnFlowTest {

    private val plan = ColumnPlan(columns = 2, columnGap = 4, glyphSize = 24f, columnWidth = 40)

    @Test
    fun `超列高换下一列且末列未满也返回`() {
        val columns = ColumnFlow.layout("甲乙丙丁戊己", plan, columnHeight = 3)
        assertEquals("满 3 字换列，共 2 列", 2, columns.size)
        assertEquals("末列未满照常返回", "丁戊己", columns[1])
    }

    @Test
    fun `装列不丢字且每列不超列高`() {
        val text = "甲乙丙丁戊己庚"
        val columns = ColumnFlow.layout(text, plan, columnHeight = 3)
        assertEquals("拼回总字数等于原文", text.length, columns.sumOf { it.length })
        assertTrue("每列不超列高", columns.all { it.length <= 3 })
        assertEquals("末列 1 字", "庚", columns.last())
    }

    @Test
    fun `空文本返回空列表不产生空列`() {
        val columns = ColumnFlow.layout("", plan, columnHeight = 3)
        assertTrue("空文本无列", columns.isEmpty())
    }

    @Test
    fun `非法方案兜底后仍能装列`() {
        val badPlan = ColumnPlan(columns = -1, columnGap = 0, glyphSize = -1f, columnWidth = 0)
        val columns = ColumnFlow.layout("甲乙丙", badPlan, columnHeight = 2)
        assertEquals("兜底后装成 2 列", 2, columns.size)
        assertEquals("兜底后不丢字", 3, columns.sumOf { it.length })
    }

    @Test
    fun `limitColumns 超出部分返回剩余文本`() {
        val columns = listOf("ab", "cd", "ef")
        val (kept, remainder) = FlowQuota.limitColumns(columns, maxColumns = 2)
        assertEquals("保留前 2 列", 2, kept.size)
        assertEquals("剩余文本为第 3 列", "ef", remainder)
    }

    @Test
    fun `maxColumns 小于等于0视为不限`() {
        val columns = listOf("ab", "cd")
        val (kept, remainder) = FlowQuota.limitColumns(columns, maxColumns = 0)
        assertEquals("不限列数原样返回", columns, kept)
        assertEquals("不限时剩余为空", "", remainder)
    }

    @Test
    fun `列数未超限时剩余为空`() {
        val columns = listOf("ab", "cd")
        val (kept, remainder) = FlowQuota.limitColumns(columns, maxColumns = 5)
        assertEquals("原样保留", columns, kept)
        assertEquals("未超限剩余为空", "", remainder)
    }

    @Test
    fun `报告输出列数单列最大字数与剩余字数`() {
        val report = FlowReporter.build(listOf("abc", "de"), remainder = "fg", nowMs = 1733654400000L)
        assertEquals("报告列数", 2, report.columns)
        assertEquals("单列最大字数", 3, report.charsPerColumn)
        assertEquals("剩余字数", 2, report.remainderChars)
    }

    @Test
    fun `空列报告三项归零`() {
        val report = FlowReporter.build(emptyList(), remainder = "", nowMs = 0L)
        assertEquals("空列列数 0", 0, report.columns)
        assertEquals("空列单列字数 0", 0, report.charsPerColumn)
        assertEquals("空剩余字数 0", 0, report.remainderChars)
    }
}
