package io.legado.app.core.host.torrentstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * torrentstep 五级分级测试。
 * 覆盖：五级定级、四道边界等值归属、缺测样本、非法边界、空态、
 * 极旱极汛、跃迁计数、缺测打断、自定义边界、占比统计、等级跨度、幂等。
 */
class StepHostTest {

    private val b = StepBoundaries.DEFAULT

    @Test
    fun `水位一点零判枯级`() {
        assertEquals(WaterLevelGrade.DRY, StepHost.classify(1.0, b))
    }

    @Test
    fun `水位三点零判低级`() {
        assertEquals(WaterLevelGrade.LOW, StepHost.classify(3.0, b))
    }

    @Test
    fun `水位五点零判常级`() {
        assertEquals(WaterLevelGrade.NORMAL, StepHost.classify(5.0, b))
    }

    @Test
    fun `水位七点零判高级`() {
        assertEquals(WaterLevelGrade.HIGH, StepHost.classify(7.0, b))
    }

    @Test
    fun `水位九点零判汛级`() {
        assertEquals(WaterLevelGrade.FLOOD, StepHost.classify(9.0, b))
    }

    @Test
    fun `边界二点零等值归入低级`() {
        assertEquals(WaterLevelGrade.LOW, StepHost.classify(2.0, b))
    }

    @Test
    fun `边界四点零等值归入常级`() {
        assertEquals(WaterLevelGrade.NORMAL, StepHost.classify(4.0, b))
    }

    @Test
    fun `边界六点零等值归入高级`() {
        assertEquals(WaterLevelGrade.HIGH, StepHost.classify(6.0, b))
    }

    @Test
    fun `边界八点零等值归入汛级`() {
        assertEquals(WaterLevelGrade.FLOOD, StepHost.classify(8.0, b))
    }

    @Test
    fun `NaN 样本记缺测且不计入任何一级`() {
        val report = StepHost.run(listOf(1.0, Double.NaN, 3.0), b)
        assertEquals(2, report.validCount)
        assertEquals(1, report.invalidCount)
        assertEquals(listOf(1), report.invalidIndices)
    }

    @Test
    fun `边界非递增返回非法边界错误码`() {
        val bad = StepBoundaries(6.0, 4.0, 2.0, 8.0)
        val report = StepHost.run(listOf(3.0), bad)
        assertEquals(StepReport.ERR_BAD_BOUNDARIES, report.errorCode)
        assertFalse(report.dominantPresent)
    }

    @Test
    fun `空序列返回零计数报告且主导级缺失标记`() {
        val report = StepHost.run(emptyList(), b)
        assertEquals(StepReport.OK, report.errorCode)
        assertEquals(0, report.validCount)
        assertFalse(report.dominantPresent)
    }

    @Test
    fun `极旱序列全部归枯且主导级为枯`() {
        val report = StepHost.run(listOf(0.2, 1.1, 0.9), b)
        assertTrue(report.counts[WaterLevelGrade.DRY] == 3)
        assertEquals(WaterLevelGrade.DRY, report.dominant)
    }

    @Test
    fun `极汛序列全部归汛`() {
        val report = StepHost.run(listOf(9.5, 12.0, 10.1), b)
        assertEquals(WaterLevelGrade.FLOOD, report.dominant)
        assertEquals(0, report.transitionCount)
    }

    @Test
    fun `枯低常三连跃迁计数为二`() {
        val report = StepHost.run(listOf(1.0, 3.0, 5.0), b)
        assertEquals(2, report.transitionCount)
    }

    @Test
    fun `缺测样本打断两侧等级相邻关系`() {
        val report = StepHost.run(listOf(1.0, Double.NaN, 3.0), b)
        assertEquals(0, report.transitionCount)
    }

    @Test
    fun `自定义边界改变定级结果`() {
        const val tight = StepBoundaries(1.0, 2.0, 3.0, 4.0)
        assertEquals(WaterLevelGrade.LOW, StepHost.classify(1.5, tight))
        assertEquals(WaterLevelGrade.FLOOD, StepHost.classify(4.5, tight))
    }

    @Test
    fun `统计占比按有效样本归一`() {
        val report = StepHost.run(listOf(1.0, 1.5, 3.0), b)
        val stats = StepStatsCalculator.from(report)
        assertEquals(0.6667, stats.proportions[WaterLevelGrade.DRY]!!, 1e-3)
        assertEquals(0.3333, stats.proportions[WaterLevelGrade.LOW]!!, 1e-3)
    }

    @Test
    fun `等级跨度为最高级序数减最低级序数`() {
        val report = StepHost.run(listOf(1.0, 7.0), b)
        val stats = StepStatsCalculator.from(report)
        assertEquals(3, stats.gradeSpan)
    }

    @Test
    fun `同一段序列跑两遍报告一致幂等`() {
        val levels = listOf(1.0, 3.0, 5.0, 7.0, 9.0)
        val first = StepHost.run(levels, b)
        val second = StepHost.run(levels, b)
        assertEquals(first.transitionCount, second.transitionCount)
        assertEquals(first.dominant, second.dominant)
    }
}
