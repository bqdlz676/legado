package io.legado.app.core.exportlayout.column

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * exportlayout/column 单测（纯 JVM，只用 org.junit）。
 * 覆盖：空输入基线、容量非法、单栏通排、双栏整段归栏不超容量、均衡高差为零、
 * 段超容量降级拆段留痕、段序守恒、兜底两栏均落版、时间戳回传。
 */
class ColumnPlannerTest {

    @Test
    fun `空输入返回空栏槽基线并留痕`() {
        val plan = ColumnPlanner.plan(emptyList(), ColumnMode.Double, linesPerColumn = 4, nowMs = 100)
        assertTrue(plan.slots.isEmpty())
        assertFalse(plan.invalid)
        assertTrue(plan.traces.any { it is ColumnTrace.EmptyInput })
        assertEquals(100, plan.recordedAtMs)
    }

    @Test
    fun `栏容量非正判 invalid 并留痕`() {
        val plan = ColumnPlanner.plan(listOf(ExportPara(0, 2, 4)), ColumnMode.Double, linesPerColumn = 0, nowMs = 200)
        assertTrue(plan.invalid)
        assertTrue(plan.traces.any { it is ColumnTrace.InvalidParameter })
        assertTrue(plan.slots.isEmpty())
    }

    @Test
    fun `单栏通排全部段落归入一栏且字数守恒`() {
        val paras = listOf(ExportPara(0, 2, 4), ExportPara(1, 3, 6), ExportPara(2, 1, 2))
        val plan = ColumnPlanner.plan(paras, ColumnMode.Single, linesPerColumn = 4, nowMs = 300)
        assertEquals(1, plan.slots.size)
        assertEquals(3, plan.totalParas)
        assertEquals(paras.sumOf { it.charCount }, plan.totalChars)
    }

    @Test
    fun `双栏整段归栏各栏不超容量且不走兜底`() {
        val paras = listOf(ExportPara(0, 2, 4), ExportPara(1, 2, 4), ExportPara(2, 2, 4))
        val plan = ColumnPlanner.plan(paras, ColumnMode.Double, linesPerColumn = 4, nowMs = 400)
        assertEquals(2, plan.slots.size)
        assertTrue(plan.slots.all { it.lineCount <= 4 })
        assertEquals(3, plan.totalParas)
        assertEquals(12, plan.totalChars)
        assertFalse(plan.fallback)
    }

    @Test
    fun `两段等高时差差为零并落均衡留痕`() {
        val paras = listOf(ExportPara(0, 3, 6), ExportPara(1, 3, 6))
        val plan = ColumnPlanner.plan(paras, ColumnMode.Double, linesPerColumn = 4, nowMs = 500)
        assertEquals(0, plan.heightGap)
        val balanced = plan.traces.filterIsInstance<ColumnTrace.Balanced>().firstOrNull()
        assertTrue(balanced != null)
        assertEquals(3, balanced!!.leftLines)
        assertEquals(3, balanced.rightLines)
    }

    @Test
    fun `单段超容量降级拆段并回指段号留痕`() {
        val paras = listOf(ExportPara(0, 2, 4), ExportPara(1, 10, 20))
        val plan = ColumnPlanner.plan(paras, ColumnMode.Double, linesPerColumn = 4, nowMs = 600)
        assertTrue(plan.fallback)
        val split = plan.traces.filterIsInstance<ColumnTrace.ParagraphSplitFallback>().firstOrNull()
        assertTrue(split != null)
        assertEquals(1, split!!.paraId)
        assertTrue(split.fitLines >= 0)
        assertEquals(600, plan.recordedAtMs)
    }

    @Test
    fun `非兜底路径段序保持不变`() {
        val paras = listOf(ExportPara(0, 1, 2), ExportPara(1, 2, 4), ExportPara(2, 1, 2))
        val plan = ColumnPlanner.plan(paras, ColumnMode.Double, linesPerColumn = 3, nowMs = 700)
        val ids = plan.slots.flatMap { it.paras }.map { it.id }
        assertEquals(listOf(0, 1, 2), ids)
    }

    @Test
    fun `兜底路径两栏均有落版`() {
        val paras = listOf(ExportPara(0, 2, 4), ExportPara(1, 10, 20))
        val plan = ColumnPlanner.plan(paras, ColumnMode.Double, linesPerColumn = 4, nowMs = 800)
        assertTrue(plan.slots[0].paras.isNotEmpty())
        assertTrue(plan.slots[1].paras.isNotEmpty())
    }
}
