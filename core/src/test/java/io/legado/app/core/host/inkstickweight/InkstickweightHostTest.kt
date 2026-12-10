package io.legado.app.core.host.inkstickweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// inkstickweight 单测：覆盖正常排序、TopK、贡献分解、两套方案、边界、非法入参、幂等、空态。
class InkstickweightHostTest {

    // 正常排序：浓度与墨量双高者排首行。
    @Test
    fun normalRankPutsStrongestFirst() {
        val samples = listOf(
            WeightSample("A", 0.9, 5.0),
            WeightSample("B", 0.5, 3.0)
        )
        val outcome = InkstickweightHost.rank(samples, 2)
        assertTrue(outcome.ok)
        assertEquals("A", outcome.rows.first().sample.id)
    }

    // TopK=1：只返一行，名次为 1。
    @Test
    fun topKOneReturnsSingleRow() {
        val samples = listOf(
            WeightSample("A", 0.9, 5.0),
            WeightSample("B", 0.5, 3.0)
        )
        val outcome = InkstickweightHost.rank(samples, 1)
        assertEquals(1, outcome.rows.size)
        assertEquals(1, outcome.rows.first().rank)
    }

    // 贡献分解：浓度项加墨量项等于总分。
    @Test
    fun contributionPartsSumToTotal() {
        val samples = listOf(WeightSample("A", 0.8, 4.0))
        val outcome = InkstickweightHost.rank(samples, 1, WeightScheme.BALANCED)
        val c = outcome.rows.first().contribution
        assertEquals(c.concPart + c.amountPart, c.total, 1e-12)
    }

    // 均权方案：两项权重各半。
    @Test
    fun balancedSchemeWeightsAreHalf() {
        assertEquals(0.5, WeightScheme.BALANCED.weightConcentration, 1e-12)
        assertEquals(0.5, WeightScheme.BALANCED.weightAmount, 1e-12)
    }

    // 浓墨优先：高浓度低墨样反超高墨低浓度样；均权下后者居首。
    @Test
    fun darkPriorFavorsConcentration() {
        val samples = listOf(
            WeightSample("A", 1.0, 0.0),
            WeightSample("B", 0.2, 100.0)
        )
        val balanced = InkstickweightHost.rank(samples, 2, WeightScheme.BALANCED)
        assertEquals("B", balanced.rows.first().sample.id)
        val dark = InkstickweightHost.rank(samples, 2, WeightScheme.DARK_PRIOR)
        assertEquals("A", dark.rows.first().sample.id)
    }

    // 同分兜底：总分相同时按 id 升序，保证排序幂等稳定。
    @Test
    fun tieBreaksByIdAscending() {
        val samples = listOf(
            WeightSample("B", 0.5, 0.0),
            WeightSample("A", 0.5, 0.0)
        )
        val outcome = InkstickweightHost.rank(samples, 2)
        assertEquals("A", outcome.rows.first().sample.id)
    }

    // 空表：合法出口，行为空，榜首占位不返 null。
    @Test
    fun emptySampleListIsValid() {
        val outcome = InkstickweightHost.rank(emptyList(), 5)
        assertTrue(outcome.ok)
        assertTrue(outcome.rows.isEmpty())
        assertEquals(WeightConstants.EMPTY_TOP_ID, InkstickweightHost.topId(outcome))
    }

    // K=0：返空行表，不抛异常。
    @Test
    fun kZeroReturnsEmptyRows() {
        val samples = listOf(WeightSample("A", 0.8, 4.0))
        val outcome = InkstickweightHost.rank(samples, 0)
        assertTrue(outcome.ok)
        assertTrue(outcome.rows.isEmpty())
    }

    // 负 TopK：返回 K_INVALID 错误码。
    @Test
    fun negativeKReturnsKError() {
        val samples = listOf(WeightSample("A", 0.8, 4.0))
        val outcome = InkstickweightHost.rank(samples, -1)
        assertTrue(!outcome.ok)
        assertEquals(WeightErrorCode.K_INVALID.code, outcome.code)
    }

    // NaN 浓度：判非有限。
    @Test
    fun nanConcentrationReturnsNonFinite() {
        val samples = listOf(WeightSample("A", Double.NaN, 4.0))
        val outcome = InkstickweightHost.rank(samples, 1)
        assertTrue(!outcome.ok)
        assertEquals(WeightErrorCode.NON_FINITE.code, outcome.code)
    }

    // 浓度超上界：返回浓度错误码。
    @Test
    fun overOneConcentrationReturnsConcentrationError() {
        val samples = listOf(WeightSample("A", 1.2, 4.0))
        val outcome = InkstickweightHost.rank(samples, 1)
        assertTrue(!outcome.ok)
        assertEquals(WeightErrorCode.CONCENTRATION_INVALID.code, outcome.code)
    }

    // 负浓度：返回浓度错误码。
    @Test
    fun negativeConcentrationReturnsConcentrationError() {
        val samples = listOf(WeightSample("A", -0.2, 4.0))
        val outcome = InkstickweightHost.rank(samples, 1)
        assertTrue(!outcome.ok)
        assertEquals(WeightErrorCode.CONCENTRATION_INVALID.code, outcome.code)
    }

    // 负墨量：返回墨量错误码。
    @Test
    fun negativeAmountReturnsAmountError() {
        val samples = listOf(WeightSample("A", 0.8, -1.0))
        val outcome = InkstickweightHost.rank(samples, 1)
        assertTrue(!outcome.ok)
        assertEquals(WeightErrorCode.AMOUNT_INVALID.code, outcome.code)
    }

    // 墨量超上限：返回墨量错误码。
    @Test
    fun overMaxAmountReturnsAmountError() {
        val samples = listOf(WeightSample("A", 0.8, WeightConstants.MAX_AMOUNT + 1.0))
        val outcome = InkstickweightHost.rank(samples, 1)
        assertTrue(!outcome.ok)
        assertEquals(WeightErrorCode.AMOUNT_INVALID.code, outcome.code)
    }

    // 幂等：同一样例表两次排序，id 顺序逐字一致。
    @Test
    fun rankIsIdempotent() {
        val samples = listOf(
            WeightSample("A", 0.9, 5.0),
            WeightSample("B", 0.5, 3.0),
            WeightSample("C", 0.7, 2.0)
        )
        val first = InkstickweightHost.rank(samples, 3).rows.map { it.sample.id }
        val second = InkstickweightHost.rank(samples, 3).rows.map { it.sample.id }
        assertEquals(first, second)
    }

    // 统计自检：名次从 1 连续，总分单调不增。
    @Test
    fun statsChecksSequentialRanksAndOrder() {
        val samples = listOf(
            WeightSample("A", 0.9, 5.0),
            WeightSample("B", 0.5, 3.0),
            WeightSample("C", 0.7, 2.0)
        )
        val outcome = InkstickweightHost.rank(samples, 3)
        assertTrue(InkstickweightStats.ranksAreSequential(outcome.rows))
        assertTrue(InkstickweightStats.totalsAreNonIncreasing(outcome.rows))
    }

    // 方案对比：两套方案榜首编号非空占位。
    @Test
    fun schemeComparisonHasTopIds() {
        val samples = listOf(
            WeightSample("A", 0.9, 5.0),
            WeightSample("B", 0.5, 3.0)
        )
        val comparison = InkstickweightHost.compareSchemes(samples)
        assertNotNull(comparison.balancedTopId)
        assertNotNull(comparison.darkPriorTopId)
    }

    // 墨量全零：墨量项得分全为 0，浓度项仍按浓度计分。
    @Test
    fun zeroAmountYieldsZeroAmountPart() {
        val samples = listOf(WeightSample("A", 0.8, 0.0))
        val outcome = InkstickweightHost.rank(samples, 1)
        val c = outcome.rows.first().contribution
        assertEquals(0.0, c.amountPart, 1e-12)
        assertTrue(c.concPart > 0.0)
    }

    // 边界等号：浓度 0 与 1、墨量 0 与 10000 均判合法放行。
    @Test
    fun boundaryValuesAreAccepted() {
        val samples = listOf(
            WeightSample("A", 0.0, 0.0),
            WeightSample("B", 1.0, WeightConstants.MAX_AMOUNT)
        )
        val outcome = InkstickweightHost.rank(samples, 2)
        assertTrue(outcome.ok)
        assertEquals(2, outcome.rows.size)
    }

    // K 超样例数：截断为全部样例，不抛异常。
    @Test
    fun kLargerThanSampleSizeReturnsAll() {
        val samples = listOf(
            WeightSample("A", 0.9, 5.0),
            WeightSample("B", 0.5, 3.0)
        )
        val outcome = InkstickweightHost.rank(samples, 5)
        assertEquals(2, outcome.rows.size)
    }

    // 非法样例被过滤；空表最大墨量记 0。
    @Test
    fun validSamplesDropIllegalAndMaxAmountEmptyIsZero() {
        val mixed = listOf(
            WeightSample("A", 0.8, 4.0),
            WeightSample("B", 1.2, 4.0)
        )
        val kept = InkstickweightHost.validSamples(mixed)
        assertEquals(1, kept.size)
        assertEquals(0.0, InkstickweightHost.maxAmountOf(emptyList()), 1e-12)
    }
}
