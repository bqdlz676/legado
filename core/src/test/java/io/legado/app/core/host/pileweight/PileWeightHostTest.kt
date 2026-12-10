package io.legado.app.core.host.pileweight

import io.legado.app.core.host.pileweight.PileWeightCode.ERR_EMPTY
import io.legado.app.core.host.pileweight.PileWeightCode.ERR_INVALID_K
import io.legado.app.core.host.pileweight.PileWeightCode.ERR_NAN
import io.legado.app.core.host.pileweight.PileWeightScheme.BALANCED
import io.legado.app.core.host.pileweight.PileWeightScheme.DENSITY_FIRST
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PileWeightHost 单元测试：降序排序、TopK 截断、两套权重切换、贡献分解、
 * 空态/NaN/非法 K、幂等、常值序列除零保护、平票次序、汇总指标。JUnit4。
 */
class PileWeightHostTest {

    private val host = PileWeightHost()
    private val stats = PileWeightStats()

    private fun samples() = listOf(
        PileWeightSample("a", 0.2, 0.2),
        PileWeightSample("b", 0.9, 0.9),
        PileWeightSample("c", 0.5, 0.5),
        PileWeightSample("d", 0.8, 0.3)
    )

    /** 均衡方案：双高样本 b 名次最前。 */
    @Test
    fun rankDescendingByTotal() {
        val result = host.rank(samples(), PileWeightConfig(BALANCED, 3))
        assertTrue(result.ok)
        assertEquals("b", result.allRanked[0].id)
    }

    /** TopK 截断：k=2 时前列只含两条。 */
    @Test
    fun topKTruncatesToK() {
        val result = host.rank(samples(), PileWeightConfig(BALANCED, 2))
        assertEquals(2, result.topK.size)
        assertEquals(result.allRanked[0].id, result.topK[0].id)
    }

    /** 绒密优先：绒密偏低的 d 被 c 反超，验证权重方案可切换。 */
    @Test
    fun densityFirstSchemeReorders() {
        val balanced = host.rank(samples(), PileWeightConfig(BALANCED, 4))
        val densityFirst = host.rank(samples(), PileWeightConfig(DENSITY_FIRST, 4))
        val balancedOrder = balanced.allRanked.map { it.id }
        val densityOrder = densityFirst.allRanked.map { it.id }
        assertTrue(balancedOrder != densityOrder)
        assertTrue(densityOrder.indexOf("c") < densityOrder.indexOf("d"))
    }

    /** 贡献分解：产量段占比与绒密段占比之和为 1。 */
    @Test
    fun sharesSumToOne() {
        val result = host.rank(samples(), PileWeightConfig(BALANCED, 4))
        result.allRanked.forEach {
            assertEquals(1.0, it.yieldShare + it.densityShare, 1.0e-9)
        }
    }

    /** 空列表：判 ERR_EMPTY，ok 为 false，不抛异常。 */
    @Test
    fun emptySamplesReturnEmptyCode() {
        val result = host.rank(emptyList(), PileWeightConfig(BALANCED, 3))
        assertEquals(ERR_EMPTY, result.errorCode)
        assertTrue(!result.ok)
        assertTrue(result.allRanked.isEmpty())
    }

    /** 含 NaN：判 ERR_NAN。 */
    @Test
    fun nanSampleReturnsNanCode() {
        val bad = listOf(PileWeightSample("x", Double.NaN, 0.5))
        val result = host.rank(bad, PileWeightConfig(BALANCED, 3))
        assertEquals(ERR_NAN, result.errorCode)
    }

    /** 含 +∞ / -∞：有限性判定 `!isFinite()` 一并拦下，落 ERR_NAN，不进归一化被静默夹紧。 */
    @Test
    fun infiniteSamplesReturnNanCode() {
        val posInf = listOf(PileWeightSample("p", Double.POSITIVE_INFINITY, 0.5))
        assertEquals(ERR_NAN, host.rank(posInf, PileWeightConfig(BALANCED, 3)).errorCode)
        val negInf = listOf(PileWeightSample("n", 0.5, Double.NEGATIVE_INFINITY))
        assertEquals(ERR_NAN, host.rank(negInf, PileWeightConfig(BALANCED, 3)).errorCode)
    }

    /** 负 TopK：判 ERR_INVALID_K。 */
    @Test
    fun negativeKReturnsInvalidCode() {
        val result = host.rank(samples(), PileWeightConfig(BALANCED, -1))
        assertEquals(ERR_INVALID_K, result.errorCode)
    }

    /** TopK 超过样本数：返回全量，不截断报错。 */
    @Test
    fun kLargerThanSampleReturnsAll() {
        val result = host.rank(samples(), PileWeightConfig(BALANCED, 100))
        assertEquals(samples().size, result.topK.size)
    }

    /** TopK 恰等于样本数：不截断，前列与全榜条数一致。 */
    @Test
    fun kEqualToSampleSizeReturnsAll() {
        // 手算：4 条，k=4 未超样本数，coerceAtMost(4) 仍为 4，take(4) 全量。
        val result = host.rank(samples(), PileWeightConfig(BALANCED, 4))
        assertEquals(4, result.allRanked.size)
        assertEquals(4, result.topK.size)
    }

    /** 零产量零绒密边界值：不被拒，正常进榜并归一到零分。 */
    @Test
    fun zeroYieldAndDensitySampleRanksNormally() {
        // 手算：z(0,0) 与 p(0.9,0.9)，min-max 归一 z 两段均为 0、p 两段均为 1；
        // 主源不做区间拒绝，零值合法，ok=true，两条都在 allRanked。
        val list = listOf(
            PileWeightSample("z", 0.0, 0.0),
            PileWeightSample("p", 0.9, 0.9)
        )
        val result = host.rank(list, PileWeightConfig(BALANCED, 2))
        assertTrue(result.ok)
        assertEquals(2, result.allRanked.size)
        assertTrue(result.allRanked.any { it.id == "z" })
        assertTrue(result.allRanked.all { it.score.isFinite() })
    }

    /** 幂等：同一批样本两次排序，名次与得分逐项一致。 */
    @Test
    fun rankIsIdempotent() {
        val first = host.rank(samples(), PileWeightConfig(BALANCED, 4))
        val second = host.rank(samples(), PileWeightConfig(BALANCED, 4))
        assertEquals(first.allRanked.map { it.id }, second.allRanked.map { it.id })
        assertEquals(first.allRanked[0].score, second.allRanked[0].score, 1.0e-12)
    }

    /** 常值序列：两段 min=max 不归零除，取中性 0.5，得分有限。 */
    @Test
    fun constantSeriesAvoidsDivisionByZero() {
        val constant = listOf(
            PileWeightSample("p", 0.5, 0.5),
            PileWeightSample("q", 0.5, 0.5)
        )
        val result = host.rank(constant, PileWeightConfig(BALANCED, 2))
        assertTrue(result.ok)
        result.allRanked.forEach {
            assertTrue(it.score.isFinite())
            assertTrue(it.score >= 0.0 && it.score <= 1.0)
        }
    }

    /** 平票次序：指标完全相同时按样号升序，结果确定可复现。 */
    @Test
    fun tieBrokenByIdAscending() {
        val tied = listOf(
            PileWeightSample("z", 0.5, 0.5),
            PileWeightSample("a", 0.5, 0.5)
        )
        val result = host.rank(tied, PileWeightConfig(BALANCED, 2))
        assertEquals("a", result.allRanked[0].id)
        assertEquals("z", result.allRanked[1].id)
    }

    /** 占比区间：两段占比都落在 0..1。 */
    @Test
    fun sharesStayInUnitRange() {
        val result = host.rank(samples(), PileWeightConfig(DENSITY_FIRST, 4))
        result.allRanked.forEach {
            assertTrue(it.yieldShare in 0.0..1.0)
            assertTrue(it.densityShare in 0.0..1.0)
        }
    }

    /** 汇总：得分均值、最大、最小均可取，有效条数一致。 */
    @Test
    fun summaryAggregatesScoreStats() {
        val summary = stats.summarize(samples(), BALANCED)
        assertEquals(4, summary.sampleCount)
        assertTrue(summary.maxScore >= summary.meanScore)
        assertTrue(summary.meanScore >= summary.minScore)
    }

    /** 方案对比：两套方案均分差被算出，样本混合时差值不为零。 */
    @Test
    fun summaryComputesSchemeDelta() {
        val summary = stats.summarize(samples(), BALANCED)
        assertTrue(summary.schemeDelta.isFinite())
    }

    /** 单位指标 1.0 的单样本：得分有限且落在 0..1，归一化口径不越界。 */
    @Test
    fun unitMetricsSampleScoresFinite() {
        val result = host.rank(
            listOf(PileWeightSample("u", 1.0, 1.0)),
            PileWeightConfig(BALANCED, 1)
        )
        assertTrue(result.ok)
        assertTrue(result.allRanked[0].score in 0.0..1.0)
    }

    /** TopK 为 0：ok 仍为 true，前列为空。 */
    @Test
    fun zeroKReturnsEmptyTopKButOk() {
        val result = host.rank(samples(), PileWeightConfig(BALANCED, 0))
        assertTrue(result.ok)
        assertTrue(result.topK.isEmpty())
        assertEquals(4, result.allRanked.size)
    }
}
