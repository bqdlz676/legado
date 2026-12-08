package io.legado.app.core.host.marketstallform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摊面测算 Host 单测：覆盖正常公式、边界（0/1/极大/NaN）、非法入参、
 * 幂等、空态与达标归属。断言数值带浮点容差，错误码逐条对照 Model 枚举。
 */
class MarketstallformHostTest {

    private val host = MarketstallformHost

    @Test
    fun `正常测算返回成功结果`() {
        val outcome = host.measure(FormInput(10.0, 4.0, 5))
        assertTrue(outcome is FormOutcome.Ok)
    }

    @Test
    fun `单档面积等于总面积除以档位数`() {
        val outcome = host.measure(FormInput(10.0, 4.0, 5)) as FormOutcome.Ok
        assertEquals(8.0, outcome.measure.stallArea, 1.0e-9)
    }

    @Test
    fun `通道宽按档间与端头过道均分`() {
        val outcome = host.measure(FormInput(10.0, 4.0, 5)) as FormOutcome.Ok
        assertEquals(10.0 / 6.0, outcome.measure.aisleWidth, 1.0e-9)
    }

    @Test
    fun `可容人流按有效面积乘密度且宽过道不加成`() {
        val outcome = host.measure(FormInput(10.0, 4.0, 5)) as FormOutcome.Ok
        val walkable = 10.0 * 4.0 * MarketstallformHost.WALKABLE_RATIO
        assertEquals(walkable * MarketstallformHost.CROWD_DENSITY, outcome.measure.capacity, 1.0e-9)
    }

    @Test
    fun `宽度为零返回非正错误码`() {
        val outcome = host.measure(FormInput(0.0, 4.0, 5)) as FormOutcome.Fail
        assertEquals(FormErrorCode.WIDTH_NON_POSITIVE.code, outcome.error.code)
    }

    @Test
    fun `进深为零返回非正错误码`() {
        val outcome = host.measure(FormInput(10.0, 0.0, 5)) as FormOutcome.Fail
        assertEquals(FormErrorCode.DEPTH_NON_POSITIVE.code, outcome.error.code)
    }

    @Test
    fun `档位数为零返回非正错误码`() {
        val outcome = host.measure(FormInput(10.0, 4.0, 0)) as FormOutcome.Fail
        assertEquals(FormErrorCode.STALLS_NON_POSITIVE.code, outcome.error.code)
    }

    @Test
    fun `负宽度返回非正错误码`() {
        val outcome = host.measure(FormInput(-3.0, 4.0, 5)) as FormOutcome.Fail
        assertEquals(FormErrorCode.WIDTH_NON_POSITIVE.code, outcome.error.code)
    }

    @Test
    fun `宽度为NaN返回有限性错误码`() {
        val outcome = host.measure(FormInput(Double.NaN, 4.0, 5)) as FormOutcome.Fail
        assertEquals(FormErrorCode.NOT_A_FINITE_NUMBER.code, outcome.error.code)
    }

    @Test
    fun `进深为无穷大返回有限性错误码`() {
        val outcome = host.measure(FormInput(10.0, Double.POSITIVE_INFINITY, 5)) as FormOutcome.Fail
        assertEquals(FormErrorCode.NOT_A_FINITE_NUMBER.code, outcome.error.code)
    }

    @Test
    fun `超上限规模返回极巨错误码`() {
        val outcome = host.measure(FormInput(600.0, 4.0, 5)) as FormOutcome.Fail
        assertEquals(FormErrorCode.OVERSIZE.code, outcome.error.code)
    }

    @Test
    fun `低于最小粒度返回极微错误码`() {
        val outcome = host.measure(FormInput(0.05, 4.0, 5)) as FormOutcome.Fail
        assertEquals(FormErrorCode.UNDERSIZE.code, outcome.error.code)
    }

    @Test
    fun `同一输入两次测算结果一致即幂等`() {
        val first = host.measure(FormInput(8.0, 3.0, 4))
        val second = host.measure(FormInput(8.0, 3.0, 4))
        assertEquals(first, second)
    }

    @Test
    fun `通道宽达标判定不低于一点二米`() {
        val ok = host.measure(FormInput(10.0, 4.0, 5)) as FormOutcome.Ok
        val narrow = host.measure(FormInput(6.0, 4.0, 5)) as FormOutcome.Ok
        assertTrue(host.isPassable(ok.measure))
        assertFalse(host.isPassable(narrow.measure))
    }

    @Test
    fun `空批汇总全部计数为零`() {
        val summary = MarketstallformStats.summarize(emptyList())
        assertEquals(0, summary.count)
        assertEquals(0, summary.okCount)
        assertEquals(0.0, summary.avgStallArea, 1.0e-9)
    }

    @Test
    fun `批量汇总只对成功样本求均值并统计达标`() {
        val results = listOf(
            host.measure(FormInput(10.0, 4.0, 5)),
            host.measure(FormInput(8.0, 2.0, 4)),
            host.measure(FormInput(0.0, 4.0, 5))
        )
        val summary = MarketstallformStats.summarize(results)
        assertEquals(3, summary.count)
        assertEquals(2, summary.okCount)
        assertEquals(1, summary.failCount)
        assertEquals(9, summary.totalStalls)
        assertTrue(summary.avgStallArea > 0.0)
    }

    @Test
    fun `double row aisle splits by per row count`() {
        assertEquals(2.5, host.doubleRowAisleWidth(10.0, 5), 1.0e-9)
    }

    @Test
    fun `gap to passable returns zero when met and missing meters otherwise`() {
        val met = host.measure(FormInput(10.0, 4.0, 5)) as FormOutcome.Ok
        val narrow = host.measure(FormInput(6.0, 4.0, 5)) as FormOutcome.Ok
        assertEquals(0.0, host.gapToPassable(met.measure), 1.0e-9)
        assertEquals(0.2, host.gapToPassable(narrow.measure), 1.0e-9)
    }

    @Test
    fun `stall tier boundaries map to buckets`() {
        assertEquals(StallTier.SMALL, host.stallTier(2.0))
        assertEquals(StallTier.STANDARD, host.stallTier(4.0))
        assertEquals(StallTier.LARGE, host.stallTier(8.0))
    }

    @Test
    fun `all failed batch summary falls back to empty`() {
        val results = listOf(
            host.measure(FormInput(0.0, 4.0, 5)),
            host.measure(FormInput(10.0, 0.0, 5))
        )
        val summary = MarketstallformStats.summarize(results)
        assertEquals(0, summary.okCount)
        assertEquals(0.0, summary.avgStallArea, 1.0e-9)
        assertEquals(0.0, summary.minStallArea, 1.0e-9)
    }

    @Test
    fun `tier distribution counts three buckets`() {
        val results = listOf(
            host.measure(FormInput(10.0, 4.0, 5)),
            host.measure(FormInput(8.0, 2.0, 4))
        )
        val dist = MarketstallformStats.tierDistribution(results)
        assertTrue(dist.small + dist.standard + dist.large == 2)
    }

    @Test
    fun `actual density divides capacity by walkable area`() {
        val ok = host.measure(FormInput(10.0, 4.0, 5)) as FormOutcome.Ok
        val totalArea = 10.0 * 4.0
        val expected = ok.measure.capacity / (totalArea * MarketstallformHost.WALKABLE_RATIO)
        assertEquals(expected, host.actualDensity(ok.measure, totalArea), 1.0e-9)
    }
}
