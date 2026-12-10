package io.legado.app.core.host.axlestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 载重阶测试：五阶正常归属、边界左闭右开、非法入参、幂等、空态逐项覆盖。
 */
class AxleStepHostTest {

    private fun levelOf(load: Double): StepLevel {
        val result = AxleStepHost.classify(load)
        assertTrue("应当成功", result is StepResult.Success)
        return (result as StepResult.Success).stats.level
    }

    private fun failureCodeOf(load: Double): StepErrorCode {
        val result = AxleStepHost.classify(load)
        assertTrue("应当失败", result is StepResult.Failure)
        return (result as StepResult.Failure).check.code
    }

    @Test
    fun `半吨落轻阶`() {
        assertEquals(StepLevel.LIGHT, levelOf(0.5))
    }

    @Test
    fun `两吨落常阶`() {
        assertEquals(StepLevel.NORMAL, levelOf(2.0))
    }

    @Test
    fun `五吨落重阶`() {
        assertEquals(StepLevel.HEAVY, levelOf(5.0))
    }

    @Test
    fun `十吨落大阶`() {
        assertEquals(StepLevel.LARGE, levelOf(10.0))
    }

    @Test
    fun `二十吨落超阶`() {
        assertEquals(StepLevel.OVER, levelOf(20.0))
    }

    @Test
    fun `分界一点零归常阶左闭右开`() {
        assertEquals(StepLevel.NORMAL, levelOf(1.0))
    }

    @Test
    fun `分界三点零归重阶`() {
        assertEquals(StepLevel.HEAVY, levelOf(3.0))
    }

    @Test
    fun `分界八点零归大阶`() {
        assertEquals(StepLevel.LARGE, levelOf(8.0))
    }

    @Test
    fun `分界十五点零归超阶`() {
        assertEquals(StepLevel.OVER, levelOf(15.0))
    }

    @Test
    fun `零点九九九仍归轻阶`() {
        assertEquals(StepLevel.LIGHT, levelOf(0.999))
    }

    @Test
    fun `载重 NaN 判 E_NAN`() {
        assertEquals(StepErrorCode.E_NAN, failureCodeOf(Double.NaN))
    }

    @Test
    fun `载重无穷判 E_INFINITE`() {
        assertEquals(StepErrorCode.E_INFINITE, failureCodeOf(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `负载重判 E_NEGATIVE`() {
        assertEquals(StepErrorCode.E_NEGATIVE, failureCodeOf(-0.5))
    }

    @Test
    fun `重复落阶幂等一致`() {
        val first = AxleStepHost.classify(5.0)
        val second = AxleStepHost.classify(5.0)
        assertEquals(first::class, second::class)
        val a = (first as StepResult.Success).stats
        val b = (second as StepResult.Success).stats
        assertTrue(a.sameRank(b))
    }

    @Test
    fun `零载重归轻阶下界闭`() {
        assertEquals(StepLevel.LIGHT, levelOf(0.0))
    }

    @Test
    fun `失败分支返回确定非法对象`() {
        val result = AxleStepHost.classify(-1.0)
        val failure = result as StepResult.Failure
        assertTrue(failure.check.code != StepErrorCode.OK)
        assertTrue(failure.check.message.isNotEmpty())
    }

    @Test
    fun `阶序号与枚举序号一致`() {
        val stats = (AxleStepHost.classify(5.0) as StepResult.Success).stats
        assertEquals(StepLevel.HEAVY.rank, stats.rank)
    }

    @Test
    fun `分界点探测命中与不命中`() {
        assertTrue(AxleStepHost.isAtBoundary(3.0))
        assertFalse(AxleStepHost.isAtBoundary(2.0))
    }

    @Test
    fun `合法阶数固定五档`() {
        assertEquals(5, AxleStepHost.legalLevelCount())
    }

    @Test
    fun `阶表五档区间与边界注记`() {
        val table = AxleStepHost.boundaryTable()
        assertEquals(5, table.size)
        assertEquals("[0.0, 1.0)", table.first().intervalText())
        assertTrue(table.last().intervalText().contains("∞"))
        assertEquals("重", AxleStepHost.boundaryOf(StepLevel.HEAVY).label)
        assertEquals("非法", AxleStepHost.boundaryOf(StepLevel.ILLEGAL).label)
    }

    @Test
    fun `输入对象走同一落阶口径`() {
        val result = AxleStepHost.classifyInput(AxleStepInput(2.0))
        assertTrue(result is StepResult.Success)
        assertEquals(StepLevel.NORMAL, (result as StepResult.Success).stats.level)
    }

    @Test
    fun `升降阶邻接封底封顶`() {
        assertEquals(StepLevel.NORMAL, AxleStepHost.nextLevel(StepLevel.LIGHT))
        assertEquals(StepLevel.OVER, AxleStepHost.nextLevel(StepLevel.OVER))
        assertEquals(StepLevel.LIGHT, AxleStepHost.nextLevel(StepLevel.ILLEGAL))
        assertEquals(StepLevel.LIGHT, AxleStepHost.previousLevel(StepLevel.LIGHT))
        assertEquals(StepLevel.LARGE, AxleStepHost.previousLevel(StepLevel.OVER))
        assertEquals(StepLevel.LIGHT, AxleStepHost.previousLevel(StepLevel.ILLEGAL))
    }

    @Test
    fun `按阶号反查阶别`() {
        assertEquals(StepLevel.LIGHT, AxleStepHost.levelByRank(1))
        assertEquals(StepLevel.OVER, AxleStepHost.levelByRank(5))
        assertEquals(StepLevel.ILLEGAL, AxleStepHost.levelByRank(99))
    }

    @Test
    fun `合法阶顺序表轻到超`() {
        assertEquals(
            listOf(StepLevel.LIGHT, StepLevel.NORMAL, StepLevel.HEAVY, StepLevel.LARGE, StepLevel.OVER),
            AxleStepHost.legalLevels()
        )
    }

    @Test
    fun `两载重落阶先后比较`() {
        assertTrue(AxleStepHost.compare(20.0, 5.0) > 0)
        assertTrue(AxleStepHost.compare(5.0, 20.0) < 0)
        assertEquals(0, AxleStepHost.compare(5.0, 5.0))
        assertEquals(0, AxleStepHost.compare(-1.0, -2.0))
    }

    @Test
    fun `数值域判定有限非负`() {
        assertTrue(AxleStepHost.withinNumericDomain(5.0))
        assertFalse(AxleStepHost.withinNumericDomain(Double.NaN))
        assertFalse(AxleStepHost.withinNumericDomain(-1.0))
        assertFalse(AxleStepHost.withinNumericDomain(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `阶宽与阶中点快照`() {
        val spans = AxleStepHost.spanSnapshot()
        assertEquals(1.0, spans[StepLevel.LIGHT]!!, 1e-12)
        assertEquals(Double.POSITIVE_INFINITY, spans[StepLevel.OVER]!!, 1e-12)
        val mids = AxleStepHost.midpointSnapshot()
        assertEquals(0.5, mids[StepLevel.LIGHT]!!, 1e-12)
        assertEquals(15.0, mids[StepLevel.OVER]!!, 1e-12)
    }

    @Test
    fun `限速限轴政策取值`() {
        assertEquals(60.0, AxleStepHost.speedLimit(StepLevel.LIGHT), 1e-12)
        assertEquals(15.0, AxleStepHost.speedLimit(StepLevel.OVER), 1e-12)
        assertEquals(0.0, AxleStepHost.speedLimit(StepLevel.ILLEGAL), 1e-12)
        assertEquals(2, AxleStepHost.axleLimit(StepLevel.LIGHT))
        assertEquals(6, AxleStepHost.axleLimit(StepLevel.OVER))
        assertEquals(1, AxleStepHost.axleLimit(StepLevel.ILLEGAL))
        assertTrue(StepPolicy.isConservative(StepLevel.LARGE))
        assertFalse(StepPolicy.isConservative(StepLevel.LIGHT))
    }

    @Test
    fun `高低阶计数与坏载重兜底`() {
        assertEquals(0, AxleStepHost.levelsBelow(StepLevel.LIGHT))
        assertEquals(2, AxleStepHost.levelsBelow(StepLevel.HEAVY))
        assertEquals(4, AxleStepHost.levelsBelow(StepLevel.OVER))
        assertEquals(0, AxleStepHost.levelsBelow(StepLevel.ILLEGAL))
        assertEquals(4, AxleStepHost.levelsAbove(StepLevel.LIGHT))
        assertEquals(1, AxleStepHost.levelsAbove(StepLevel.LARGE))
        assertEquals(0, AxleStepHost.levelsAbove(StepLevel.OVER))
        assertEquals(4, AxleStepHost.levelsAbove(StepLevel.ILLEGAL))
        assertEquals(0.0, AxleStepHost.clampLoad(Double.NaN), 1e-12)
        assertEquals(0.0, AxleStepHost.clampLoad(-1.0), 1e-12)
        assertEquals(5.0, AxleStepHost.clampLoad(5.0), 1e-12)
    }

    @Test
    fun `单行描述与下界单调性自检`() {
        assertTrue(AxleStepHost.describe(5.0).contains("重"))
        assertEquals(0.0, AxleStepHost.lowerBound(), 1e-12)
        assertTrue(AxleStepHost.boundariesMonotonic())
    }

    @Test
    fun `边界对象区间判定与阶内归一`() {
        val normal = AxleStepHost.boundaryOf(StepLevel.NORMAL)
        assertTrue(normal.contains(1.0))
        assertFalse(normal.contains(3.0))
        assertEquals(2.0, normal.span(), 1e-12)
        assertEquals(2.0, normal.midpoint(), 1e-12)
        assertFalse(normal.isBottomLevel())
        val heavy = AxleStepHost.boundaryOf(StepLevel.HEAVY)
        assertEquals(0.4, (AxleStepHost.classify(5.0) as StepResult.Success).stats.positionInLevel(heavy), 1e-12)
        assertTrue(AxleStepHost.boundaryOf(StepLevel.OVER).isTopLevel())
    }

    @Test
    fun `统计注记中段判断与快照字段`() {
        val heavy = (AxleStepHost.classify(5.0) as StepResult.Success).stats
        val light = (AxleStepHost.classify(0.5) as StepResult.Success).stats
        assertTrue(heavy.isMiddleLevel())
        assertFalse(light.isMiddleLevel())
        assertTrue(heavy.sameRank(heavy))
        assertFalse(heavy.sameRank(light))
        assertTrue(heavy.oneLine().contains("重"))
        assertEquals("HEAVY", heavy.snapshot()["level"])
        assertEquals(3, heavy.snapshot()["rank"])
    }
}
