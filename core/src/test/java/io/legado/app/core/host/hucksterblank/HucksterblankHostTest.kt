package io.legado.app.core.host.hucksterblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底 Host 单测：覆盖六种异常归类、常规输入、数值规整、
 * 归类优先级、幂等、空态汇总与部分 NaN 边界。
 */
class HucksterblankHostTest {

    private val host = HucksterblankHost

    @Test
    fun `空摊面宽为零归入空摊面`() {
        val report = host.classify(BlankInput(0.0, 4.0, 5.0))
        assertEquals(BlankKind.EMPTY_SURFACE, report.kind)
    }

    @Test
    fun `进深为零归入零进深`() {
        val report = host.classify(BlankInput(4.0, 0.0, 5.0))
        assertEquals(BlankKind.ZERO_DEPTH, report.kind)
    }

    @Test
    fun `档位为负归入负档位`() {
        val report = host.classify(BlankInput(4.0, 4.0, -2.0))
        assertEquals(BlankKind.NEGATIVE_STALL, report.kind)
    }

    @Test
    fun `三项全部NaN归入全NaN`() {
        val report = host.classify(BlankInput(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankKind.ALL_NAN, report.kind)
    }

    @Test
    fun `指标超过上界归入极巨`() {
        val report = host.classify(BlankInput(2.0e6, 4.0, 5.0))
        assertEquals(BlankKind.OVERSIZE, report.kind)
    }

    @Test
    fun `有限正值低于粒度归入极微`() {
        val report = host.classify(BlankInput(1.0e-10, 4.0, 5.0))
        assertEquals(BlankKind.TINY, report.kind)
    }

    @Test
    fun `常规有限输入归入正常`() {
        val report = host.classify(BlankInput(8.0, 3.0, 6.0))
        assertEquals(BlankKind.NORMAL, report.kind)
    }

    @Test
    fun `报告归类与说明均非空且数值有限`() {
        val report = host.classify(BlankInput(Double.NaN, 4.0, -1.0))
        assertFalse(report.note.isEmpty())
        assertTrue(report.normalizedWidth.isFinite())
        assertTrue(report.normalizedDepth.isFinite())
        assertTrue(report.normalizedStalls.isFinite())
    }

    @Test
    fun `NaN规整为零`() {
        val report = host.classify(BlankInput(Double.NaN, 4.0, 5.0))
        assertEquals(0.0, report.normalizedWidth, 1.0e-9)
    }

    @Test
    fun `正无穷钳制到规模上界`() {
        val report = host.classify(BlankInput(Double.POSITIVE_INFINITY, 4.0, 5.0))
        assertEquals(HucksterblankHost.OVERSIZE_BOUND, report.normalizedWidth, 1.0e-9)
    }

    @Test
    fun `负无穷钳制到负向规模上界`() {
        val report = host.classify(BlankInput(Double.NEGATIVE_INFINITY, 4.0, 5.0))
        assertEquals(-HucksterblankHost.OVERSIZE_BOUND, report.normalizedWidth, 1.0e-9)
    }

    @Test
    fun `负档位优先于空摊面判定`() {
        val report = host.classify(BlankInput(0.0, 4.0, -2.0))
        assertEquals(BlankKind.NEGATIVE_STALL, report.kind)
    }

    @Test
    fun `极巨优先于极微判定`() {
        val report = host.classify(BlankInput(2.0e6, 1.0e-10, 5.0))
        assertEquals(BlankKind.OVERSIZE, report.kind)
    }

    @Test
    fun `同一输入两次归类结果一致即幂等`() {
        val input = BlankInput(8.0, 3.0, 6.0)
        assertEquals(host.classify(input), host.classify(input))
    }

    @Test
    fun `部分NaN不归入全NaN且缺值规整为零`() {
        val report = host.classify(BlankInput(Double.NaN, 4.0, 5.0))
        assertFalse(report.kind == BlankKind.ALL_NAN)
        assertEquals(0.0, report.normalizedWidth, 1.0e-9)
    }

    @Test
    fun `空批汇总兜底计数为零`() {
        val summary = HucksterblankStats.summarize(emptyList())
        assertEquals(0, summary.count)
        assertEquals(0, summary.fallbackCount)
        assertEquals(0.0, summary.fallbackRatio, 1.0e-9)
    }

    @Test
    fun `批量汇总统计各兜底类命中条数与占比`() {
        val reports = host.classifyAll(
            listOf(
                BlankInput(0.0, 4.0, 5.0),
                BlankInput(4.0, 0.0, 5.0),
                BlankInput(4.0, 4.0, -2.0),
                BlankInput(8.0, 3.0, 6.0)
            )
        )
        val summary = HucksterblankStats.summarize(reports)
        assertEquals(4, summary.count)
        assertEquals(3, summary.fallbackCount)
        assertEquals(1, summary.normalCount)
        assertEquals(0.75, summary.fallbackRatio, 1.0e-9)
        assertEquals(1, HucksterblankStats.countOf(summary, BlankKind.EMPTY_SURFACE))
        assertTrue(HucksterblankStats.hasFallback(summary))
    }

    // 对账 · 单字段异常七档回查：缺值/无穷/超界/极微/负值/零值/正常各归一类。
    @Test
    fun `field issue seven branches`() {
        assertEquals(FieldIssue.NAN, host.fieldIssue(Double.NaN))
        assertEquals(FieldIssue.INFINITE, host.fieldIssue(Double.POSITIVE_INFINITY))
        assertEquals(FieldIssue.OVERSIZE, host.fieldIssue(2.0e6))
        assertEquals(FieldIssue.TINY, host.fieldIssue(1.0e-10))
        assertEquals(FieldIssue.NEGATIVE, host.fieldIssue(-1.0))
        assertEquals(FieldIssue.ZERO, host.fieldIssue(0.0))
        assertEquals(FieldIssue.OK, host.fieldIssue(8.0))
    }

    // 对账 · 合法诊断无异常；并列兜底取枚举序靠前的空摊面。
    @Test
    fun `clean diagnosis no anomaly and frequent kind`() {
        val clean = host.diagnose(BlankInput(8.0, 3.0, 6.0))
        assertFalse(host.hasAnyAnomaly(clean))
        val reports = host.classifyAll(
            listOf(
                BlankInput(0.0, 4.0, 5.0),
                BlankInput(4.0, 0.0, 5.0),
                BlankInput(4.0, 4.0, -2.0)
            )
        )
        val summary = HucksterblankStats.summarize(reports)
        assertEquals(BlankKind.EMPTY_SURFACE, HucksterblankStats.mostFrequentKind(summary))
    }
}
