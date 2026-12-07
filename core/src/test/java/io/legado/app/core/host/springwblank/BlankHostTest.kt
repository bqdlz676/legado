package io.legado.app.core.host.springwblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * springwblank 退化兜底测试。
 * 覆盖：六种退化输入逐一识别、正常态、缺测夹杂、边界归属、
 * 非法阈值、归一区间、统计比例、幂等、字段非空。
 */
class BlankHostTest {

    @Test
    fun `空序列识别为空态并进入保守模式`() {
        val report = BlankHost.classify(emptyList())
        assertEquals(BlankKind.EMPTY, report.kind)
        assertTrue(report.safeMode)
        assertEquals(0, report.sampleCount)
    }

    @Test
    fun `单点有限水位识别为单点`() {
        val report = BlankHost.classify(listOf(3.25))
        assertEquals(BlankKind.SINGLETON, report.kind)
        assertEquals(3.25, report.meanLevel, 1e-9)
        assertTrue(report.safeMode)
    }

    @Test
    fun `全部相等水位识别为恒水位`() {
        val report = BlankHost.classify(listOf(4.0, 4.0, 4.0))
        assertEquals(BlankKind.CONSTANT, report.kind)
        assertEquals(0.0, report.rangeM, 1e-9)
    }

    @Test
    fun `全部 NaN 识别为全缺测`() {
        val report = BlankHost.classify(listOf(Double.NaN, Double.NaN))
        assertEquals(BlankKind.ALL_NAN, report.kind)
        assertEquals(0, report.finiteCount)
        assertEquals(2, report.nanCount)
    }

    @Test
    fun `低水位序列识别为极旱`() {
        val report = BlankHost.classify(listOf(0.1, 0.4, 0.9))
        assertEquals(BlankKind.EXTREME_DROUGHT, report.kind)
        assertTrue(report.safeMode)
    }

    @Test
    fun `高水位序列识别为极汛`() {
        val report = BlankHost.classify(listOf(10.0, 12.5, 11.2))
        assertEquals(BlankKind.EXTREME_FLOOD, report.kind)
        assertTrue(report.safeMode)
    }

    @Test
    fun `中间水位序列判正常且不进保守模式`() {
        val report = BlankHost.classify(listOf(3.0, 5.0, 4.0, 6.0))
        assertEquals(BlankKind.NORMAL, report.kind)
        assertFalse(report.safeMode)
    }

    @Test
    fun `同一段序列判两遍结果一致幂等`() {
        val levels = listOf(2.0, 5.0, 3.5)
        val first = BlankHost.classify(levels)
        val second = BlankHost.classify(levels)
        assertEquals(first.kind, second.kind)
        assertEquals(first.meanLevel, second.meanLevel, 1e-9)
    }

    @Test
    fun `缺测夹杂时有限计数与缺测计数分别正确`() {
        val report = BlankHost.classify(listOf(2.0, Double.NaN, 4.0, Double.NaN))
        assertEquals(4, report.sampleCount)
        assertEquals(2, report.finiteCount)
        assertEquals(2, report.nanCount)
    }

    @Test
    fun `报告文案与数值字段均不为空`() {
        val report = BlankHost.classify(listOf(1.0, 2.0))
        assertTrue(report.note.isNotBlank())
        assertTrue(report.minLevel.isFinite())
        assertTrue(report.maxLevel.isFinite())
    }

    @Test
    fun `最大值恰好等于旱线下界仍判极旱`() {
        val report = BlankHost.classify(listOf(0.5, 1.0))
        assertEquals(BlankKind.EXTREME_DROUGHT, report.kind)
    }

    @Test
    fun `最小值恰好等于汛线下界仍判极汛`() {
        val report = BlankHost.classify(listOf(10.0, 11.0))
        assertEquals(BlankKind.EXTREME_FLOOD, report.kind)
    }

    @Test
    fun `阈值上下界倒置时不判极值`() {
        val report = BlankHost.classify(listOf(0.1, 0.2), droughtFloor = 9.0, floodCeiling = 1.0)
        assertFalse(report.kind == BlankKind.EXTREME_DROUGHT)
        assertFalse(report.kind == BlankKind.EXTREME_FLOOD)
    }

    @Test
    fun `归一水位落在零一闭区间`() {
        val report = BlankHost.classify(listOf(2.0, 8.0, 5.0))
        assertTrue(report.normalized >= 0.0)
        assertTrue(report.normalized <= 1.0)
    }

    @Test
    fun `统计有限比例与缺测比例之和为一`() {
        val report = BlankHost.classify(listOf(3.0, Double.NaN, 5.0))
        val stats = BlankStatsCalculator.from(report)
        assertEquals(1.0, stats.finiteRatio + stats.nanRatio, 1e-9)
    }

    @Test
    fun `恒水位相对极差为零`() {
        val report = BlankHost.classify(listOf(7.0, 7.0, 7.0))
        val stats = BlankStatsCalculator.from(report)
        assertEquals(0.0, stats.spreadRatio, 1e-9)
        assertTrue(stats.isDegraded)
    }

    @Test
    fun `诊断条目包含缺测与有限两项`() {
        val report = BlankHost.classify(listOf(3.0, Double.NaN))
        val stats = BlankStatsCalculator.from(report)
        assertTrue(stats.diagnostics.any { it.startsWith("缺测比例") })
        assertTrue(stats.diagnostics.any { it.startsWith("有限比例") })
    }

    @Test
    fun `单点水位均值等于样本本身`() {
        val report = BlankHost.classify(listOf(6.75))
        assertEquals(report.minLevel, report.meanLevel, 1e-9)
        assertEquals(report.maxLevel, report.meanLevel, 1e-9)
    }
}
