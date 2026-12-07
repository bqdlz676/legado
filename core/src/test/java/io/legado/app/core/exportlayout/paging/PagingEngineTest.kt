package io.legado.app.core.exportlayout.paging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * exportlayout/paging 单测（纯 JVM，只用 org.junit）。
 * 覆盖：空输入基线、容量非法、按行厚分页不超容量、页数向上取整、行序守恒、
 * 孤行回收留痕、回收后每页非空、末页填充、填充拉回行数留痕、段首标记保留、
 * 单页文档不触发回收填充、时间戳回传。
 */
class PagingEngineTest {

    private fun line(text: String, paraId: Int, isParaStart: Boolean) =
        ExportLine(text = text, paraId = paraId, isParaStart = isParaStart)

    private fun singleParaLines(count: Int): List<ExportLine> =
        (1..count).map { line("l$it", paraId = 0, isParaStart = it == 1) }

    @Test
    fun `空输入返回空页序列基线并留痕`() {
        val plan = PagingEngine.paginate(emptyList(), linesPerPage = 4, minFill = 2, nowMs = 100)
        assertTrue(plan.pages.isEmpty())
        assertTrue(plan.traces.any { it is PagingTrace.EmptyInput })
        assertEquals(100, plan.recordedAtMs)
        assertFalse(plan.invalid)
    }

    @Test
    fun `每页行数非正判 invalid 并留痕`() {
        val plan = PagingEngine.paginate(listOf(line("a", 0, true)), linesPerPage = 0, minFill = 2, nowMs = 200)
        assertTrue(plan.invalid)
        assertTrue(plan.traces.any { it is PagingTrace.InvalidParameter })
    }

    @Test
    fun `按行厚分页每页不超容量且行数守恒`() {
        val lines = singleParaLines(10)
        val plan = PagingEngine.paginate(lines, linesPerPage = 4, minFill = 2, nowMs = 300)
        assertTrue(plan.pages.all { it.lines.size <= 4 })
        assertEquals(10, plan.totalLines)
    }

    @Test
    fun `页数按行数向上取整`() {
        val lines = singleParaLines(10)
        val plan = PagingEngine.paginate(lines, linesPerPage = 4, minFill = 2, nowMs = 310)
        assertEquals(3, plan.pages.size)
    }

    @Test
    fun `分页后行顺序与原文一致`() {
        val lines = singleParaLines(10)
        val plan = PagingEngine.paginate(lines, linesPerPage = 4, minFill = 2, nowMs = 320)
        val out = plan.pages.flatMap { it.lines }.map { it.text }
        assertEquals(lines.map { it.text }, out)
    }

    @Test
    fun `页底孤行被回收并落留痕`() {
        val lines = singleParaLines(7)
        val plan = PagingEngine.paginate(lines, linesPerPage = 4, minFill = 2, nowMs = 400)
        assertEquals(1, plan.widowRecovered)
        assertTrue(plan.traces.any { it is PagingTrace.WidowRecovered })
    }

    @Test
    fun `回收后每页至少保留一行`() {
        val lines = singleParaLines(7)
        val plan = PagingEngine.paginate(lines, linesPerPage = 4, minFill = 2, nowMs = 410)
        assertTrue(plan.pages.all { it.lines.isNotEmpty() })
    }

    @Test
    fun `末页不足下限从前页拉回至满`() {
        val lines = singleParaLines(7)
        val plan = PagingEngine.paginate(lines, linesPerPage = 5, minFill = 4, nowMs = 500)
        assertEquals(4, plan.pages.last().lines.size)
        assertTrue(plan.filledLast)
    }

    @Test
    fun `末页填充拉回行数留痕`() {
        val lines = singleParaLines(7)
        val plan = PagingEngine.paginate(lines, linesPerPage = 5, minFill = 4, nowMs = 510)
        val filled = plan.traces.filterIsInstance<PagingTrace.LastPageFilled>().firstOrNull()
        assertTrue(filled != null)
        assertEquals(1, filled!!.pulled)
    }

    @Test
    fun `段首行标记随落版保留`() {
        val lines = singleParaLines(7)
        val plan = PagingEngine.paginate(lines, linesPerPage = 4, minFill = 2, nowMs = 520)
        val out = plan.pages.flatMap { it.lines }.map { it.isParaStart }
        assertEquals(lines.map { it.isParaStart }, out)
    }

    @Test
    fun `单页文档不触发回收与填充`() {
        val lines = singleParaLines(3)
        val plan = PagingEngine.paginate(lines, linesPerPage = 5, minFill = 4, nowMs = 600)
        assertEquals(1, plan.pages.size)
        assertEquals(0, plan.widowRecovered)
        assertFalse(plan.filledLast)
    }

    @Test
    fun `时间戳随回执回传`() {
        val lines = singleParaLines(3)
        val plan = PagingEngine.paginate(lines, linesPerPage = 5, minFill = 4, nowMs = 610)
        assertEquals(610, plan.recordedAtMs)
    }
}
