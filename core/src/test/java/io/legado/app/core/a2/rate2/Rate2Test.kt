package io.legado.app.core.a2.rate2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rate2 三件（Model / Rate2 / Rate2Stats2）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：线性比率 growth = current/base − 1；除零 INVALID 返 NaN；
 * 负基 ASSUMED 照算代数比；CAGR = (末/首)^(1/期数) − 1；占比负项钳 0 再归一。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Rate2Test {

    /** 正常：环比增长 20%，ratio 1.2、growth 0.2，标 PLAIN。 */
    @Test
    fun popPlainGrowth() {
        val r = Rate2.periodOverPeriod(current = 120.0, base = 100.0)
        assertEquals(RateKind2.PERIOD_OVER_PERIOD, r.kind)
        assertEquals(1.2, r.ratio, 1e-9)
        assertEquals(0.2, r.growth, 1e-9)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正常：同比下滑 10%，ratio 0.9、growth −0.1，体例标签为 YEAR_ON_YEAR。 */
    @Test
    fun yoyPlainDecline() {
        val r = Rate2.yearOnYear(current = 180.0, base = 200.0)
        assertEquals(RateKind2.YEAR_ON_YEAR, r.kind)
        assertEquals(0.9, r.ratio, 1e-9)
        assertEquals(-0.1, r.growth, 1e-9)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正常：两年从 100 到 121，CAGR 恰为 10%。 */
    @Test
    fun cagrPlainTwoYear() {
        val r = Rate2.compoundGrowth(first = 100.0, last = 121.0, periods = 2)
        assertEquals(1.21, r.ratio, 1e-9)
        assertEquals(0.10, r.growth, 1e-9)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正常：三项占比归一后和为 1，各分量按原比分摊。 */
    @Test
    fun proportionsPlainSumToOne() {
        val p = Rate2.proportions(listOf(1.0, 2.0, 3.0))
        assertEquals(6.0, p.total, 1e-9)
        assertEquals(1.0 / 6.0, p.normalized[0], 1e-9)
        assertEquals(2.0 / 6.0, p.normalized[1], 1e-9)
        assertEquals(3.0 / 6.0, p.normalized[2], 1e-9)
        assertEquals(1.0, p.normalized.sum(), 1e-9)
        assertEquals(Mark2.PLAIN, p.mark)
    }

    /** 正常：等权两项各占一半。 */
    @Test
    fun proportionEqualWeights() {
        val p = Rate2.proportions(listOf(2.0, 2.0))
        assertEquals(0.5, p.normalized[0], 1e-9)
        assertEquals(0.5, p.normalized[1], 1e-9)
    }

    /** 非法：基数为零除零，ratio / growth 返 NaN 占位，标 INVALID。 */
    @Test
    fun zeroBaseInvalid() {
        val r = Rate2.periodOverPeriod(current = 50.0, base = 0.0)
        assertTrue(r.ratio.isNaN())
        assertTrue(r.growth.isNaN())
        assertEquals(Mark2.INVALID, r.mark)
    }

    /** 边界：基数为负照算代数比（1.2），但标 ASSUMED，不冒充增长口径。 */
    @Test
    fun negativeBaseAssumed() {
        val r = Rate2.periodOverPeriod(current = -120.0, base = -100.0)
        assertEquals(1.2, r.ratio, 1e-9)
        assertEquals(0.2, r.growth, 1e-9)
        assertEquals(Mark2.ASSUMED, r.mark)
    }

    /** 边界：占比负项钳 0 后归一，标 CLAMPED，被钳项分量为 0。 */
    @Test
    fun proportionNegativeClamped() {
        val p = Rate2.proportions(listOf(3.0, -1.0, 6.0))
        assertEquals(9.0, p.total, 1e-9)
        assertEquals(1.0 / 3.0, p.normalized[0], 1e-9)
        assertEquals(0.0, p.normalized[1], 1e-9)
        assertEquals(2.0 / 3.0, p.normalized[2], 1e-9)
        assertEquals(Mark2.CLAMPED, p.mark)
    }

    /** 边界：首尾持平，CAGR 为 0，比率为 1。 */
    @Test
    fun cagrFlatZeroGrowth() {
        val r = Rate2.compoundGrowth(first = 50.0, last = 50.0, periods = 3)
        assertEquals(1.0, r.ratio, 1e-9)
        assertEquals(0.0, r.growth, 1e-9)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正常：画像累加器对账轮次 / 比率条数 / 占比条数 / 三态分桶与负分项。 */
    @Test
    fun recorderSnapshotCounters() {
        val recorder = Rate2Stats2Recorder()
        recorder.recordRate(Rate2.periodOverPeriod(120.0, 100.0))
        recorder.recordRate(Rate2.periodOverPeriod(50.0, 0.0))
        recorder.recordProportion(Rate2.proportions(listOf(3.0, -1.0, 6.0)))
        val s = recorder.snapshot()
        assertEquals(3L, s.rounds)
        assertEquals(2L, s.ratioCount)
        assertEquals(1L, s.proportionCount)
        assertEquals(1L, s.invalidCount)
        assertEquals(1L, s.clampedCount)
        assertEquals(1L, s.negativePartCount)
        assertEquals(0L, s.assumedCount)
        assertEquals(Rate2Stats2.Empty, Rate2Stats2Recorder().snapshot())
    }

    /** 非法：空分项无法归一，normalized 为空，标 INVALID。 */
    @Test
    fun proportionEmptyInvalid() {
        val p = Rate2.proportions(emptyList())
        assertTrue(p.normalized.isEmpty())
        assertEquals(0.0, p.total, 1e-9)
        assertEquals(Mark2.INVALID, p.mark)
    }

    /** 非法：分项全为负，钳 0 后合计 ≤0，标 INVALID。 */
    @Test
    fun proportionAllNegativeInvalid() {
        val p = Rate2.proportions(listOf(-1.0, -2.0))
        assertTrue(p.normalized.isEmpty())
        assertEquals(Mark2.INVALID, p.mark)
    }

    /** 非法：期数非正（0 或负），复合增长不可估，标 INVALID。 */
    @Test
    fun cagrPeriodsNonPositiveInvalid() {
        assertEquals(Mark2.INVALID, Rate2.compoundGrowth(100.0, 120.0, periods = 0).mark)
        assertEquals(Mark2.INVALID, Rate2.compoundGrowth(100.0, 120.0, periods = -1).mark)
    }

    /** 非法：首期为零除零，CAGR 占位 NaN，标 INVALID。 */
    @Test
    fun cagrFirstZeroInvalid() {
        val r = Rate2.compoundGrowth(first = 0.0, last = 50.0, periods = 2)
        assertTrue(r.growth.isNaN())
        assertEquals(Mark2.INVALID, r.mark)
    }

    /** 边界：首期为负（且首末期异号），复合增长率返 NaN 占位，标 ASSUMED。 */
    @Test
    fun cagrFirstNegativeAssumed() {
        val r = Rate2.compoundGrowth(first = -100.0, last = 50.0, periods = 2)
        assertTrue(r.growth.isNaN())
        assertEquals(Mark2.ASSUMED, r.mark)
    }
}
