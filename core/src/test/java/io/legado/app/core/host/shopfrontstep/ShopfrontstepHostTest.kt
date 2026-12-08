package io.legado.app.core.host.shopfrontstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 市集五阶 Host 单测：覆盖五阶正常落阶、边界值、就高定级、别名归属、
 * 非法入参、幂等与空态汇总。
 */
class ShopfrontstepHostTest {

    private val host = ShopfrontstepHost

    @Test
    fun `村集档摊档客流落入最低阶`() {
        val outcome = host.classify(10.0, 300.0) as StepOutcome.Ok
        assertEquals(MarketTier.VILLAGE, outcome.result.tier)
    }

    @Test
    fun `镇市档摊档客流落入第二阶`() {
        val outcome = host.classify(30.0, 800.0) as StepOutcome.Ok
        assertEquals(MarketTier.TOWN, outcome.result.tier)
    }

    @Test
    fun `县市档摊档客流落入第三阶`() {
        val outcome = host.classify(100.0, 3000.0) as StepOutcome.Ok
        assertEquals(MarketTier.COUNTY, outcome.result.tier)
    }

    @Test
    fun `州市档摊档客流落入第四阶`() {
        val outcome = host.classify(400.0, 10000.0) as StepOutcome.Ok
        assertEquals(MarketTier.PREFECTURE, outcome.result.tier)
    }

    @Test
    fun `都会市档摊档客流落入最高阶`() {
        val outcome = host.classify(900.0, 40000.0) as StepOutcome.Ok
        assertEquals(MarketTier.METROPOLIS, outcome.result.tier)
    }

    @Test
    fun `边界值二十摊五百客流仍属村集`() {
        val outcome = host.classify(20.0, 500.0) as StepOutcome.Ok
        assertEquals(MarketTier.VILLAGE, outcome.result.tier)
    }

    @Test
    fun `边界值二十一摊五百零一客流升入镇市`() {
        val outcome = host.classify(21.0, 501.0) as StepOutcome.Ok
        assertEquals(MarketTier.TOWN, outcome.result.tier)
    }

    @Test
    fun `两指标不齐时按较高阶归属`() {
        val outcome = host.classify(10.0, 40000.0) as StepOutcome.Ok
        assertEquals(MarketTier.METROPOLIS, outcome.result.tier)
        assertEquals(1, outcome.result.stallRank)
        assertEquals(5, outcome.result.visitorRank)
    }

    @Test
    fun `别名墟归入村集`() {
        val outcome = host.resolveAlias("墟") as StepOutcome.Ok
        assertEquals(MarketTier.VILLAGE, outcome.result.tier)
    }

    @Test
    fun `别名京城归入都会市`() {
        val outcome = host.resolveAlias("京城") as StepOutcome.Ok
        assertEquals(MarketTier.METROPOLIS, outcome.result.tier)
    }

    @Test
    fun `未收录别名返回未知层级错误码`() {
        val outcome = host.resolveAlias("八卦镇") as StepOutcome.Fail
        assertEquals(StepErrorCode.UNKNOWN_ALIAS.code, outcome.error.code)
    }

    @Test
    fun `负摊档数返回负值错误码`() {
        val outcome = host.classify(-5.0, 300.0) as StepOutcome.Fail
        assertEquals(StepErrorCode.NEGATIVE_METRIC.code, outcome.error.code)
    }

    @Test
    fun `客流为NaN返回有限性错误码`() {
        val outcome = host.classify(10.0, Double.NaN) as StepOutcome.Fail
        assertEquals(StepErrorCode.NOT_A_FINITE_NUMBER.code, outcome.error.code)
    }

    @Test
    fun `空集零摊零客流不入阶`() {
        val outcome = host.classify(0.0, 0.0) as StepOutcome.Fail
        assertEquals(StepErrorCode.NEGATIVE_METRIC.code, outcome.error.code)
    }

    @Test
    fun `同一输入两次落阶结果一致即幂等`() {
        assertEquals(host.classify(30.0, 800.0), host.classify(30.0, 800.0))
    }

    @Test
    fun `空批汇总计数为零且主导层级为空`() {
        val summary = ShopfrontstepStats.summarize(emptyList())
        assertEquals(0, summary.count)
        assertNull(summary.dominant)
    }

    @Test
    fun `批量汇总分层计数并选出主导层级`() {
        val results = listOf(
            host.classify(10.0, 300.0),
            host.classify(30.0, 800.0),
            host.classify(40.0, 900.0),
            host.classify(900.0, 40000.0),
            host.classify(-1.0, 1.0)
        )
        val summary = ShopfrontstepStats.summarize(results)
        assertEquals(5, summary.count)
        assertEquals(4, summary.okCount)
        assertEquals(1, summary.failCount)
        assertEquals(MarketTier.TOWN, summary.dominant)
        assertEquals(2, summary.tierCounts[MarketTier.TOWN.rank])
    }

    // 主路径：摊档 1、客流 1 为村集下界等号，不向上升阶，两指标阶序均为 1。
    @Test
    fun `village lower bound one stays village`() {
        val outcome = host.classify(1.0, 1.0) as StepOutcome.Ok
        assertEquals(MarketTier.VILLAGE, outcome.result.tier)
        assertEquals(1, outcome.result.stallRank)
        assertEquals(1, outcome.result.visitorRank)
    }

    // 边界：摊档 801、客流 30001 为都会市下界等号，归属最高阶，两指标阶序均为 5。
    @Test
    fun `metropolis lower bound equal ranks metropolis`() {
        val outcome = host.classify(801.0, 30001.0) as StepOutcome.Ok
        assertEquals(MarketTier.METROPOLIS, outcome.result.tier)
        assertEquals(5, outcome.result.stallRank)
        assertEquals(5, outcome.result.visitorRank)
    }
}
