package io.legado.app.core.kinsoku

import io.legado.app.core.kinsoku.report.ReportBuilder
import io.legado.app.core.kinsoku.report.ReportRender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 报告层测试：非法/移动计数、三表截断、两种渲染行式与空报告兜底。 */
class AdjustReportTest {

    @Test
    fun `非法计数与移动计数区分`() {
        val report = ReportBuilder.build(
            listOf(0, 1, 2),
            listOf(2, 4, 6),
            listOf(2, 5, 6)
        )
        assertEquals(3, report.illegalCount())
        assertEquals(1, report.movedCount())
    }

    @Test
    fun `三表长度不等按最短截断`() {
        val report = ReportBuilder.build(
            listOf(0, 1, 2, 3, 4),
            listOf(0, 1, 2),
            listOf(0, 1, 2, 3)
        )
        assertEquals(3, report.records.size)
        assertEquals(0, report.records[0].index)
        assertEquals(2, report.records[2].to)
    }

    @Test
    fun `渲染输出移动与保持两种行式`() {
        val report = ReportBuilder.build(
            listOf(0, 1),
            listOf(4, 7),
            listOf(5, 7)
        )
        val lines = ReportRender.render(report)
        assertEquals(2, lines.size)
        assertEquals("第1点 4→5", lines[0])
        assertEquals("第2点 保持 7", lines[1])
        assertTrue(lines[0].contains("→"))
        assertTrue(lines[1].contains("保持"))
    }

    @Test
    fun `渲染顺序与记录一致`() {
        val report = ReportBuilder.build(
            listOf(0, 1, 2),
            listOf(10, 20, 30),
            listOf(12, 20, 33)
        )
        val lines = ReportRender.render(report)
        assertEquals("第1点 10→12", lines[0])
        assertEquals("第2点 保持 20", lines[1])
        assertEquals("第3点 30→33", lines[2])
    }

    @Test
    fun `空报告计数为零且渲染空列表`() {
        val report = ReportBuilder.build(emptyList(), emptyList(), emptyList())
        assertEquals(0, report.illegalCount())
        assertEquals(0, report.movedCount())
        assertTrue(ReportRender.render(report).isEmpty())
    }
}
