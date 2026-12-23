package io.legado.app.core.paginate

import io.legado.app.core.paginate.flow.ChapterFlow
import io.legado.app.core.paginate.flow.FlowAnchor
import io.legado.app.core.paginate.flow.PaginateReport
import io.legado.app.core.paginate.flow.anchorOf
import io.legado.app.core.paginate.flow.pageOfAnchor
import io.legado.app.core.paginate.flow.RebuildPlanner
import io.legado.app.core.paginate.flow.summarize
import io.legado.app.core.paginate.pager.Paginator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * flow 包单测：多章拼接、章界换算、章界不强制分页、锚点双向定位与失配、字号变化保位置、
 * 报告单行摘要。纯 JVM，只用 org.junit。
 */
class PaginateFlowTest {

    /** 装配流：定容量装载章节行流，返回已 load 的 [ChapterFlow]。 */
    private fun loadFlow(capacity: Int, chapters: List<List<String>>): ChapterFlow {
        val flow = ChapterFlow(Paginator(capacity))
        flow.load(chapters)
        return flow
    }

    private val twoChapters = listOf(listOf("a", "b"), listOf("c", "d", "e"))

    @Test
    fun `多章行流拼接成全局页表`() {
        // 红点：章内行号未归并到全局，区间覆盖断言会红。
        val flow = loadFlow(capacity = 2, twoChapters)
        val slices = flow.load(twoChapters)
        assertEquals(4, slices.last().endLine)
        assertEquals(0, slices.first().startLine)
    }

    @Test
    fun `页号换算归属章序号`() {
        // 红点：章界归属算错，chapterOfPage 断言会红。
        val flow = loadFlow(capacity = 2, twoChapters)
        assertEquals(0, flow.chapterOfPage(0))
        assertEquals(1, flow.chapterOfPage(1))
        assertEquals(1, flow.chapterOfPage(2))
    }

    @Test
    fun `章界不强制另起页可同页接排`() {
        // 红点：章界被强制翻页，总页数断言会红。
        val flow = loadFlow(capacity = 10, twoChapters)
        val slices = flow.load(twoChapters)
        assertEquals(1, slices.size)
    }

    @Test
    fun `锚点正向定位页号到章与首行`() {
        // 红点：锚点章 / 行取错，字段断言会红。
        val flow = loadFlow(capacity = 2, twoChapters)
        val slices = flow.load(twoChapters)
        val anchor = anchorOf(page = 1, slices = slices, chapterOfPage = flow::chapterOfPage)
        assertEquals(FlowAnchor(chapter = 1, line = 2), anchor)
    }

    @Test
    fun `锚点正向越界返回空`() {
        // 红点：越界页号造锚点 / 抛异常，断言会红。
        val flow = loadFlow(capacity = 2, twoChapters)
        val slices = flow.load(twoChapters)
        assertNull(anchorOf(page = 99, slices = slices, chapterOfPage = flow::chapterOfPage))
    }

    @Test
    fun `锚点反向定位全局行号到页号`() {
        // 红点：反向按行号找切片找错页，页号断言会红。
        val flow = loadFlow(capacity = 2, twoChapters)
        val slices = flow.load(twoChapters)
        val page = pageOfAnchor(FlowAnchor(chapter = 1, line = 2), slices, flow::chapterOfPage)
        assertEquals(1, page)
    }

    @Test
    fun `锚点章序失配返回空不猜落点`() {
        // 红点：章序不符仍返回页号，一致性闸失效，断言会红。
        val flow = loadFlow(capacity = 2, twoChapters)
        val slices = flow.load(twoChapters)
        assertNull(pageOfAnchor(FlowAnchor(chapter = 0, line = 2), slices, flow::chapterOfPage))
    }

    @Test
    fun `锚点反向找不到行号返回空`() {
        // 红点：超出行流的锚点被兜底到末页 / 抛异常，断言会红。
        val flow = loadFlow(capacity = 2, twoChapters)
        val slices = flow.load(twoChapters)
        assertNull(pageOfAnchor(FlowAnchor(chapter = 1, line = 99), slices, flow::chapterOfPage))
    }

    @Test
    fun `字号变化后按当前页首行折算新页号`() {
        // 红点：未锚定首行而按页比例漂移，新页号断言会红。
        val oldPages = Paginator(linesPerPage = 3).paginate(totalLines = 10)
        val newPage = RebuildPlanner.replan(oldPages, newLinesPerPage = 5, currentPage = 3)
        assertEquals(1, newPage)
    }

    @Test
    fun `重规划旧表为空返回第零页`() {
        // 红点：空表 replan 抛异常 / 返回负页号，断言会红。
        assertEquals(0, RebuildPlanner.replan(emptyList(), newLinesPerPage = 5, currentPage = 0))
    }

    @Test
    fun `重规划新容量为零兜底按一行`() {
        // 红点：容量 0 触发除零，用例崩溃 / 页号断言会红。
        val oldPages = Paginator(3).paginate(10)
        assertEquals(0, RebuildPlanner.replan(oldPages, newLinesPerPage = 0, currentPage = 0))
    }

    @Test
    fun `重规划当前页越界先夹取再折算`() {
        // 红点：越界当前页未夹取导致取切片越界 / 抛异常，断言会红。
        val oldPages = Paginator(3).paginate(10)
        val newPage = RebuildPlanner.replan(oldPages, newLinesPerPage = 2, currentPage = 99)
        assertFalse(newPage < 0)
    }

    @Test
    fun `报告摘要为单行不含换行`() {
        // 红点：摘要混入换行符，状态行拼接会断行，断言会红。
        val report = PaginateReport(totalLines = 10, totalPages = 4, linesPerPage = 3, fontScale = 1.0f)
        val summary = summarize(report)
        assertFalse(summary.contains("\n"))
        assertFalse(summary.contains("\r"))
    }

    @Test
    fun `报告摘要倍率保留两位小数`() {
        // 红点：倍率精度丢失 / 小数点 locale 异化，摘要内容断言会红。
        val report = PaginateReport(totalLines = 10, totalPages = 4, linesPerPage = 3, fontScale = 1.25f)
        val summary = summarize(report)
        assertTrue(summary.contains("1.25"))
    }
}
