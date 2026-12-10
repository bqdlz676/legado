package io.legado.app.core.host.bearingplateweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BearingPlateWeightHost 单元测试：排序方向、TopK 截断、两套权重、贡献分解、
 * 占比自洽、平分兜底、非法入参、方案切换、幂等、空态统计。JUnit4。
 */
class BearingPlateWeightHostTest {

    private val host = BearingPlateWeightHost()

    /** 排序降序：总分高的盘片名次靠前。 */
    @Test
    fun rankDescendingByTotal() {
        val items = listOf(
            BearingPlateWeightItem("a", 0.2, 0.2),
            BearingPlateWeightItem("b", 0.9, 0.9),
            BearingPlateWeightItem("c", 0.5, 0.5)
        )
        val result = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 3)
        )
        assertTrue(result.ok)
        assertEquals("b", result.allRanked[0].id)
        assertEquals("c", result.allRanked[1].id)
        assertEquals("a", result.allRanked[2].id)
    }

    /** TopK 截断：请求 2 条只返回前 2。 */
    @Test
    fun topKTruncates() {
        val items = listOf(
            BearingPlateWeightItem("a", 0.1, 0.1),
            BearingPlateWeightItem("b", 0.8, 0.8),
            BearingPlateWeightItem("c", 0.5, 0.5)
        )
        val result = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 2)
        )
        assertEquals(2, result.rankedCount())
        assertEquals("b", result.topK[0].id)
    }

    /** 均衡方案权重为 0.5 / 0.5。 */
    @Test
    fun balancedWeights() {
        assertEquals(0.5, BearingPlateWeightScheme.BALANCED.densityWeight, 1e-9)
        assertEquals(0.5, BearingPlateWeightScheme.BALANCED.errorWeight, 1e-9)
    }

    /** 精度优先方案权重为 0.3 / 0.7。 */
    @Test
    fun precisionFirstWeights() {
        assertEquals(0.3, BearingPlateWeightScheme.PRECISION_FIRST.densityWeight, 1e-9)
        assertEquals(0.7, BearingPlateWeightScheme.PRECISION_FIRST.errorWeight, 1e-9)
    }

    /** 贡献分解：两项贡献之和等于总分。 */
    @Test
    fun contributionsSumToTotal() {
        val items = listOf(BearingPlateWeightItem("x", 0.6, 0.4))
        val result = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.PRECISION_FIRST, 1)
        )
        val ranked = result.allRanked.first()
        assertTrue(ranked.contributionsMatch())
        assertEquals(0.3 * 0.6, ranked.densityContrib, 1e-9)
        assertEquals(0.7 * 0.4, ranked.errorContrib, 1e-9)
    }

    /** 占比自洽：密度段占比与误差段占比之和为 1。 */
    @Test
    fun sharesSumToUnit() {
        val items = listOf(BearingPlateWeightItem("x", 0.6, 0.4))
        val result = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.PRECISION_FIRST, 1)
        )
        val ranked = result.allRanked.first()
        assertTrue(ranked.sharesMatch())
    }

    /** 密度段占比：密度贡献 / 总分。 */
    @Test
    fun densityShareComputed() {
        val items = listOf(BearingPlateWeightItem("x", 0.6, 0.4))
        val result = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.PRECISION_FIRST, 1)
        )
        val ranked = result.allRanked.first()
        val total = ranked.densityContrib + ranked.errorContrib
        assertEquals(ranked.densityContrib / total, ranked.densityShare, 1e-9)
    }

    /** 平分兜底：总分相同时按 id 字典序升序。 */
    @Test
    fun tieBreakByIdAsc() {
        val items = listOf(
            BearingPlateWeightItem("banana", 0.5, 0.5),
            BearingPlateWeightItem("apple", 0.5, 0.5)
        )
        val result = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 2)
        )
        assertEquals("apple", result.allRanked[0].id)
        assertEquals("banana", result.allRanked[1].id)
    }

    /** 非法入参：空榜回空错误码，不抛异常。 */
    @Test
    fun emptyListRejected() {
        val result = host.rank(
            emptyList(), BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 3)
        )
        assertFalse(result.ok)
        assertEquals(BearingPlateWeightCode.ERR_EMPTY.code, result.code)
    }

    /** 非法入参：TopK 为零回 K 非法错误码。 */
    @Test
    fun zeroTopKRejected() {
        val items = listOf(BearingPlateWeightItem("a", 0.5, 0.5))
        val result = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 0)
        )
        assertFalse(result.ok)
        assertEquals(BearingPlateWeightCode.ERR_TOPK_INVALID.code, result.code)
    }

    /** 非法入参：分数含 NaN 回分数非法错误码。 */
    @Test
    fun nanScoreRejected() {
        val items = listOf(BearingPlateWeightItem("a", Double.NaN, 0.5))
        val result = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 1)
        )
        assertFalse(result.ok)
        assertEquals(BearingPlateWeightCode.ERR_SCORE_NAN.code, result.code)
    }

    /** 非法入参：空标识回 id 非法错误码。 */
    @Test
    fun blankIdRejected() {
        val items = listOf(BearingPlateWeightItem(" ", 0.5, 0.5))
        val result = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 1)
        )
        assertFalse(result.ok)
        assertEquals(BearingPlateWeightCode.ERR_ID_BLANK.code, result.code)
    }

    /** 方案切换：同一批盘片换精度优先方案，榜首总分随之改变。 */
    @Test
    fun reswitchChangesScore() {
        val items = listOf(BearingPlateWeightItem("a", 0.9, 0.2))
        val first = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 1)
        )
        val second = host.reswitch(items, first, BearingPlateWeightScheme.PRECISION_FIRST)
        assertTrue(second.ok)
        assertFalse(kotlin.math.abs(first.topScore() - second.topScore()) <= 1e-9)
    }

    /** 幂等：同一输入排两次，id 序列与总分一致。 */
    @Test
    fun rankTwiceIdempotent() {
        val items = listOf(
            BearingPlateWeightItem("a", 0.3, 0.6),
            BearingPlateWeightItem("b", 0.8, 0.4)
        )
        val config = BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 2)
        assertTrue(host.sameInputTwice(items, config))
    }

    /** 榜首依赖项：密度贡献不低于误差贡献时判为密度主导。 */
    @Test
    fun leadingContributor() {
        val items = listOf(BearingPlateWeightItem("a", 0.9, 0.2))
        val result = host.rank(
            items, BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 1)
        )
        assertEquals("密度", host.leadingContributor(result))
    }

    /** 统计：成功与失败分别计数，密度贡献占比只收成功条目。 */
    @Test
    fun statsRecordsSuccessAndError() {
        val stats = BearingPlateWeightStats()
        val ok = host.rank(
            listOf(BearingPlateWeightItem("a", 0.6, 0.4)),
            BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 1)
        )
        val bad = host.rank(
            emptyList(), BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 1)
        )
        stats.record(ok)
        stats.record(bad)
        val snap = stats.snapshot()
        assertEquals(2, snap.submissions)
        assertEquals(1, snap.successCount)
        assertEquals(1, snap.errorCount)
        assertEquals(0.5, snap.successRate, 1e-9)
        assertEquals(1, stats.countOfScheme(BearingPlateWeightScheme.BALANCED))
    }

    /** 权重和恒为 1；榜首总分与空榜回落。 */
    @Test
    fun schemeWeightSumAndTopScoreFallback() {
        assertEquals(1.0, host.schemeWeightSum(BearingPlateWeightScheme.BALANCED), 1e-9)
        assertEquals(1.0, host.schemeWeightSum(BearingPlateWeightScheme.PRECISION_FIRST), 1e-9)
        val ok = host.rank(
            listOf(BearingPlateWeightItem("a", 0.6, 0.4)),
            BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 1)
        )
        assertEquals(0.5, ok.topScore(), 1e-9)
        val empty = BearingPlateWeightResult.error(BearingPlateWeightCode.ERR_EMPTY, BearingPlateWeightScheme.BALANCED, 1)
        assertEquals(0.0, empty.topScore(), 1e-9)
        assertEquals("无", host.leadingContributor(empty))
    }

    /** 统计：上榜总数、单条均值、密度占比、榜首均值与方案分布。 */
    @Test
    fun statsAveragesShareAndSchemeDistribution() {
        val stats = BearingPlateWeightStats()
        val ok = host.rank(
            listOf(BearingPlateWeightItem("a", 0.6, 0.4)),
            BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 1)
        )
        val bad = host.rank(
            emptyList(), BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 1)
        )
        stats.recordAll(listOf(ok, bad))
        assertEquals(1, stats.rankedTotalCount())
        assertEquals(0.5, stats.averageTotalScore(), 1e-9)
        assertEquals(0.6, stats.densityContribShare(), 1e-9)
        assertEquals(0.5, stats.averageTopScore(), 1e-9)
        assertEquals(1, stats.schemeDistribution()["BALANCED"])
        assertEquals(0.5, stats.snapshot().averageTopScore, 1e-9)
        assertFalse(stats.snapshot().isEmpty())
        assertEquals("BALANCED", stats.snapshot().dominantScheme())
    }

    /** 统计复位与合并：计数相加、方案分布累加。 */
    @Test
    fun statsResetAndMerge() {
        val a = BearingPlateWeightStats()
        val ok = host.rank(
            listOf(BearingPlateWeightItem("a", 0.6, 0.4)),
            BearingPlateWeightConfig(BearingPlateWeightScheme.BALANCED, 1)
        )
        a.record(ok)
        val b = BearingPlateWeightStats()
        b.record(ok)
        a.merge(b)
        assertEquals(2, a.rankedTotalCount())
        a.reset()
        assertEquals(0, a.rankedTotalCount())
        assertTrue(a.snapshot().isEmpty())
    }
}
