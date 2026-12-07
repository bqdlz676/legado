package io.legado.app.core.host.ferryblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 退化兜底包测试：覆盖六类退化输入、正常对照、优先级、有限兜底、幂等与统计汇总。
class FerryBlankHostTest {

    private val host = FerryBlankHost()

    private fun normalSamples() = listOf(1.0, 2.0, 3.0)

    @Test
    fun `空型线返回 EMPTY_HULL 不崩溃`() {
        val report = host.evaluate(FerryBlankInput(12.0, 3.0, 1.5, emptyList()))
        assertEquals(BlankKind.EMPTY_HULL, report.kind)
        assertFalse(report.isValid)
    }

    @Test
    fun `单点采样返回 SINGLE_POINT`() {
        val report = host.evaluate(FerryBlankInput(12.0, 3.0, 1.5, listOf(1.0)))
        assertEquals(BlankKind.SINGLE_POINT, report.kind)
    }

    @Test
    fun `零吃水返回 ZERO_DRAFT`() {
        val report = host.evaluate(FerryBlankInput(12.0, 3.0, 0.0, normalSamples()))
        assertEquals(BlankKind.ZERO_DRAFT, report.kind)
    }

    @Test
    fun `全 NaN 尺寸返回 ALL_NAN`() {
        val report = host.evaluate(
            FerryBlankInput(Double.NaN, Double.NaN, Double.NaN, normalSamples())
        )
        assertEquals(BlankKind.ALL_NAN, report.kind)
    }

    @Test
    fun `极巨尺寸返回 HUGE`() {
        val report = host.evaluate(FerryBlankInput(1.0e7, 3.0, 1.5, normalSamples()))
        assertEquals(BlankKind.HUGE, report.kind)
    }

    @Test
    fun `极微尺寸返回 TINY`() {
        val report = host.evaluate(FerryBlankInput(1.0e-9, 3.0e-9, 1.5e-9, normalSamples()))
        assertEquals(BlankKind.TINY, report.kind)
    }

    @Test
    fun `任何输入都不返回 null`() {
        val inputs = listOf(
            FerryBlankInput(Double.NaN, 1.0, 1.0, emptyList()),
            FerryBlankInput(1.0, Double.POSITIVE_INFINITY, 1.0, listOf(1.0)),
            FerryBlankInput(-3.0, -2.0, -1.0, normalSamples())
        )
        for (input in inputs) {
            assertNotNull(host.evaluate(input))
        }
    }

    @Test
    fun `退化兜底指标有限且非 NaN`() {
        val report = host.evaluate(
            FerryBlankInput(Double.NaN, Double.NaN, 0.0, normalSamples())
        )
        assertFalse(report.fallbackAspect.isNaN())
        assertFalse(report.fallbackBlock.isNaN())
        assertTrue(report.fallbackAspect >= 0.0)
        assertTrue(report.fallbackBlock >= 0.0)
    }

    @Test
    fun `正常型线标记为可用`() {
        val report = host.evaluate(FerryBlankInput(12.0, 3.0, 1.5, normalSamples()))
        assertEquals(BlankKind.NORMAL, report.kind)
        assertTrue(report.isValid)
    }

    @Test
    fun `同一输入两次评估结果一致即幂等`() {
        val input = FerryBlankInput(12.0, 3.0, 1.5, normalSamples())
        val first = host.evaluate(input)
        val second = host.evaluate(input)
        assertEquals(first.kind, second.kind)
        assertEquals(first.fallbackAspect, second.fallbackAspect, 1e-12)
    }

    @Test
    fun `空批次统计返回确定零值对象`() {
        val stats = FerryBlankStatsHost().summarize(emptyList())
        assertEquals(0, stats.total)
        assertTrue(stats.byKind.isEmpty())
    }

    @Test
    fun `退化类型分类计数正确`() {
        val reports = listOf(
            host.evaluate(FerryBlankInput(12.0, 3.0, 1.5, emptyList())),
            host.evaluate(FerryBlankInput(12.0, 3.0, 0.0, normalSamples())),
            host.evaluate(FerryBlankInput(12.0, 3.0, 1.5, normalSamples()))
        )
        val stats = FerryBlankStatsHost().summarize(reports)
        assertEquals(3, stats.total)
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.byKind[BlankKind.EMPTY_HULL])
        assertEquals(1, stats.byKind[BlankKind.ZERO_DRAFT])
    }

    @Test
    fun `全 NaN 归因优先于零吃水`() {
        val report = host.evaluate(
            FerryBlankInput(Double.NaN, 3.0, 0.0, normalSamples())
        )
        assertEquals(BlankKind.ALL_NAN, report.kind)
    }

    @Test
    fun `正无穷尺寸归入 HUGE`() {
        val report = host.evaluate(
            FerryBlankInput(Double.POSITIVE_INFINITY, 3.0, 1.5, normalSamples())
        )
        assertEquals(BlankKind.HUGE, report.kind)
    }

    @Test
    fun `描述文案非空且含类型标签`() {
        val report = host.evaluate(FerryBlankInput(12.0, 3.0, 0.0, normalSamples()))
        val text = host.describe(report)
        assertTrue(text.isNotBlank())
        assertTrue(text.contains("零吃水"))
    }

    @Test
    fun `单点与零吃水可补采恢复而全 NaN 不可`() {
        assertTrue(host.isRecoverable(BlankKind.SINGLE_POINT))
        assertTrue(host.isRecoverable(BlankKind.ZERO_DRAFT))
        assertFalse(host.isRecoverable(BlankKind.ALL_NAN))
    }
}
