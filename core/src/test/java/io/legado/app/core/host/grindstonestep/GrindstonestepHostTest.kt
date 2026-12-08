package io.legado.app.core.host.grindstonestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// grindstonestep 单测：覆盖正常五阶、边界等值归属、开区间侧值、非法入参、幂等、空态。
class GrindstonestepHostTest {

    // 深色区间：0.95 落焦阶。
    @Test
    fun deepConcentrationResolvesJiao() {
        val outcome = GrindstonestepHost.resolve(0.95)
        assertTrue(outcome.ok)
        assertEquals(InkStep.JIAO, outcome.step)
    }

    // 次深区间：0.75 落浓阶。
    @Test
    fun secondDeepResolvesNong() {
        val outcome = GrindstonestepHost.resolve(0.75)
        assertTrue(outcome.ok)
        assertEquals(InkStep.NONG, outcome.step)
    }

    // 中间区间：0.55 落重阶。
    @Test
    fun middleResolvesZhong() {
        val outcome = GrindstonestepHost.resolve(0.55)
        assertTrue(outcome.ok)
        assertEquals(InkStep.ZHONG, outcome.step)
    }

    // 次浅区间：0.35 落淡阶。
    @Test
    fun secondLightResolvesDan() {
        val outcome = GrindstonestepHost.resolve(0.35)
        assertTrue(outcome.ok)
        assertEquals(InkStep.DAN, outcome.step)
    }

    // 最浅区间：0.15 落清阶。
    @Test
    fun lightConcentrationResolvesQing() {
        val outcome = GrindstonestepHost.resolve(0.15)
        assertTrue(outcome.ok)
        assertEquals(InkStep.QING, outcome.step)
    }

    // 边界等值：0.85 归焦阶（写死口径）。
    @Test
    fun boundary085BelongsJiao() {
        assertEquals(InkStep.JIAO, GrindstonestepHost.resolve(StepConstants.BOUNDARY_JIAO).step)
    }

    // 边界等值：0.65 归浓阶。
    @Test
    fun boundary065BelongsNong() {
        assertEquals(InkStep.NONG, GrindstonestepHost.resolve(StepConstants.BOUNDARY_NONG).step)
    }

    // 边界等值：0.45 归重阶。
    @Test
    fun boundary045BelongsZhong() {
        assertEquals(InkStep.ZHONG, GrindstonestepHost.resolve(StepConstants.BOUNDARY_ZHONG).step)
    }

    // 边界等值：0.25 归淡阶。
    @Test
    fun boundary025BelongsDan() {
        assertEquals(InkStep.DAN, GrindstonestepHost.resolve(StepConstants.BOUNDARY_DAN).step)
    }

    // 上闭边界：1.0 含在焦阶内。
    @Test
    fun upperBoundaryOneBelongsJiao() {
        assertEquals(InkStep.JIAO, GrindstonestepHost.resolve(1.0).step)
    }

    // 下闭边界：0.0 含在清阶内。
    @Test
    fun lowerBoundaryZeroBelongsQing() {
        assertEquals(InkStep.QING, GrindstonestepHost.resolve(0.0).step)
    }

    // 开区间侧值：0.8499 未达焦阶下界，落浓阶。
    @Test
    fun justBelowJiaoBoundaryResolvesNong() {
        assertEquals(InkStep.NONG, GrindstonestepHost.resolve(0.8499).step)
    }

    // NaN：判非有限，step 记 null，不抛异常。
    @Test
    fun nanConcentrationReturnsNonFinite() {
        val outcome = GrindstonestepHost.resolve(Double.NaN)
        assertTrue(!outcome.ok)
        assertEquals(StepErrorCode.NON_FINITE.code, outcome.code)
        assertNull(outcome.step)
    }

    // 超出上界：判区间外，step 记 null。
    @Test
    fun overOneReturnsOutOfRange() {
        val outcome = GrindstonestepHost.resolve(1.5)
        assertTrue(!outcome.ok)
        assertEquals(StepErrorCode.OUT_OF_RANGE.code, outcome.code)
        assertNull(outcome.step)
    }

    // 负值：判区间外。
    @Test
    fun negativeConcentrationReturnsOutOfRange() {
        val outcome = GrindstonestepHost.resolve(-0.1)
        assertTrue(!outcome.ok)
        assertEquals(StepErrorCode.OUT_OF_RANGE.code, outcome.code)
    }

    // 幂等：同名浓度两次落阶，code、step 逐字相等。
    @Test
    fun resolveIsIdempotent() {
        val first = GrindstonestepHost.resolve(0.55)
        val second = GrindstonestepHost.resolve(0.55)
        assertEquals(first.code, second.code)
        assertEquals(first.step, second.step)
    }

    // 空态：非法条目出口非 null，注记落“未定阶”占位。
    @Test
    fun invalidOutcomeHasDeterministicNote() {
        val outcome = GrindstonestepHost.resolve(Double.POSITIVE_INFINITY)
        assertNotNull(outcome)
        val note = GrindstonestepHost.noteOf(outcome)
        assertEquals("未定阶", note.label)
    }

    // 深浅对比：焦阶比重阶深，contrast 返回 1。
    @Test
    fun contrastJiaoDeeperThanZhong() {
        assertEquals(1, GrindstonestepHost.contrast(InkStep.JIAO, InkStep.ZHONG))
        assertEquals(-1, GrindstonestepHost.contrast(InkStep.QING, InkStep.NONG))
    }

    // 批次统计：分布计数、最深最浅与过渡次数一致。
    @Test
    fun statsSummarizesDistribution() {
        val outcomes = listOf(
            GrindstonestepHost.resolve(0.95),
            GrindstonestepHost.resolve(0.75),
            GrindstonestepHost.resolve(0.35),
            GrindstonestepHost.resolve(0.15),
            GrindstonestepHost.resolve(1.5)
        )
        val summary = GrindstonestepStats.summarize(outcomes)
        assertEquals(5, summary.total)
        assertEquals(4, summary.validCount)
        assertEquals(1, summary.invalidCount)
        assertEquals(InkStep.JIAO.label, summary.darkestLabel)
        assertEquals(InkStep.QING.label, summary.lightestLabel)
        assertTrue(summary.transitionCount >= 1)
    }

    // 边界自检表：四条边界归属与枚举口径一致。
    @Test
    fun boundaryTableMatchesEnum() {
        val table = GrindstonestepHost.boundaryTable()
        assertEquals(4, table.size)
        assertEquals(InkStep.JIAO.label, table[0].second)
        assertEquals(InkStep.DAN.label, table[3].second)
    }

    // 对账 · 深转浅相邻两次，走向拆分计数回查。
    @Test
    fun transitionSplitCountsDeepToLight() {
        val outcomes = listOf(
            GrindstonestepHost.resolve(0.95),
            GrindstonestepHost.resolve(0.75),
            GrindstonestepHost.resolve(0.35)
        )
        val split = GrindstonestepStats.transitionSplit(outcomes)
        assertEquals(2, split.deepToLight)
        assertEquals(0, split.lightToDeep)
        assertEquals(2, GrindstonestepStats.summarize(outcomes).transitionCount)
    }

    // 边界 · 阶距、同阶与序号差回查。
    @Test
    fun stepDistanceSameStepAndOrderGap() {
        assertEquals(4, GrindstonestepHost.stepDistance(InkStep.JIAO, InkStep.QING))
        assertTrue(GrindstonestepHost.sameStep(InkStep.JIAO, InkStep.JIAO))
        assertEquals(-1, GrindstonestepHost.orderGap(InkStep.NONG, InkStep.JIAO))
    }
}
