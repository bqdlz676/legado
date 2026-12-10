package io.legado.app.core.host.abacusweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AbacusWeightHost 单元测试：排序方向、TopK 截断、三套权重、贡献分解、
 * 平分兜底、非法入参、幂等、空态统计。JUnit4。
 */
class AbacusWeightHostTest {

    private val host = AbacusWeightHost()

    /** 排序降序：总分高的器具名次靠前。 */
    @Test
    fun rankDescendingByTotal() {
        val items = listOf(
            AbacusWeightItem("a", 0.2, 0.2),
            AbacusWeightItem("b", 0.9, 0.9),
            AbacusWeightItem("c", 0.5, 0.5)
        )
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.BALANCED, 3))
        assertTrue(result.ok)
        assertEquals("b", result.allRanked[0].id)
        assertEquals("c", result.allRanked[1].id)
        assertEquals("a", result.allRanked[2].id)
    }

    /** TopK 截断：请求 2 条只返回前 2。 */
    @Test
    fun topKTruncates() {
        val items = listOf(
            AbacusWeightItem("a", 0.1, 0.1),
            AbacusWeightItem("b", 0.8, 0.8),
            AbacusWeightItem("c", 0.5, 0.5)
        )
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.BALANCED, 2))
        assertEquals(2, result.rankedCount())
        assertEquals("b", result.topK[0].id)
    }

    /** 量程优先方案权重为 0.7 / 0.3。 */
    @Test
    fun rangeFirstWeights() {
        assertEquals(0.7, AbacusWeightScheme.RANGE_FIRST.rangeWeight, 1e-9)
        assertEquals(0.3, AbacusWeightScheme.RANGE_FIRST.precisionWeight, 1e-9)
    }

    /** 精度优先方案权重为 0.3 / 0.7。 */
    @Test
    fun precisionFirstWeights() {
        assertEquals(0.3, AbacusWeightScheme.PRECISION_FIRST.rangeWeight, 1e-9)
        assertEquals(0.7, AbacusWeightScheme.PRECISION_FIRST.precisionWeight, 1e-9)
    }

    /** 均衡方案权重为 0.5 / 0.5。 */
    @Test
    fun balancedWeights() {
        assertEquals(0.5, AbacusWeightScheme.BALANCED.rangeWeight, 1e-9)
        assertEquals(0.5, AbacusWeightScheme.BALANCED.precisionWeight, 1e-9)
    }

    /** 贡献分解：两项贡献之和等于总分。 */
    @Test
    fun contributionsSumToTotal() {
        val items = listOf(AbacusWeightItem("x", 0.6, 0.4))
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.RANGE_FIRST, 1))
        val ranked = result.allRanked.first()
        assertTrue(ranked.contributionsMatch())
        assertEquals(0.7 * 0.6, ranked.rangeContrib, 1e-9)
        assertEquals(0.3 * 0.4, ranked.precisionContrib, 1e-9)
    }

    /** 平分兜底：总分相同时按 id 字典序升序。 */
    @Test
    fun tieBreakByIdAsc() {
        val items = listOf(
            AbacusWeightItem("banana", 0.5, 0.5),
            AbacusWeightItem("apple", 0.5, 0.5),
            AbacusWeightItem("cherry", 0.5, 0.5)
        )
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.BALANCED, 3))
        assertEquals("apple", result.allRanked[0].id)
        assertEquals("banana", result.allRanked[1].id)
        assertEquals("cherry", result.allRanked[2].id)
    }

    /** 非法入参：空表返回空榜错误。 */
    @Test
    fun emptyItemsRejected() {
        val result = host.rank(emptyList(), AbacusWeightConfig(AbacusWeightScheme.BALANCED, 3))
        assertFalse(result.ok)
        assertEquals(AbacusWeightCode.ERR_EMPTY.code, result.code)
        assertTrue(result.topK.isEmpty())
    }

    /** 非法入参：TopK 为零。 */
    @Test
    fun zeroTopKRejected() {
        val items = listOf(AbacusWeightItem("a", 0.5, 0.5))
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.BALANCED, 0))
        assertEquals(AbacusWeightCode.ERR_TOPK_INVALID.code, result.code)
    }

    /** 非法入参：TopK 为负。 */
    @Test
    fun negativeTopKRejected() {
        val items = listOf(AbacusWeightItem("a", 0.5, 0.5))
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.BALANCED, -2))
        assertEquals(AbacusWeightCode.ERR_TOPK_INVALID.code, result.code)
    }

    /** 非法浮点：量程分 NaN。 */
    @Test
    fun nanScoreRejected() {
        val items = listOf(AbacusWeightItem("a", Double.NaN, 0.5))
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.BALANCED, 1))
        assertEquals(AbacusWeightCode.ERR_SCORE_NAN.code, result.code)
    }

    /** 非法浮点：精度分正无穷。 */
    @Test
    fun infiniteScoreRejected() {
        val items = listOf(AbacusWeightItem("a", 0.5, Double.POSITIVE_INFINITY))
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.BALANCED, 1))
        assertEquals(AbacusWeightCode.ERR_SCORE_NAN.code, result.code)
    }

    /** 非法入参：空标识。 */
    @Test
    fun blankIdRejected() {
        val items = listOf(AbacusWeightItem("  ", 0.5, 0.5))
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.BALANCED, 1))
        assertEquals(AbacusWeightCode.ERR_ID_BLANK.code, result.code)
    }

    /** TopK 大于条目数时返回全部条目，不补空位。 */
    @Test
    fun topKLargerThanSizeReturnsAll() {
        val items = listOf(
            AbacusWeightItem("a", 0.3, 0.3),
            AbacusWeightItem("b", 0.7, 0.7)
        )
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.BALANCED, 10))
        assertEquals(2, result.rankedCount())
        assertEquals(2, result.allRanked.size)
    }

    /** 幂等：同一输入排两次，id 序列与总分一致。 */
    @Test
    fun rankIsIdempotent() {
        val items = listOf(
            AbacusWeightItem("a", 0.4, 0.6),
            AbacusWeightItem("b", 0.8, 0.2)
        )
        assertTrue(host.sameInputTwice(items, AbacusWeightConfig(AbacusWeightScheme.PRECISION_FIRST, 2)))
    }

    /** 统计：成功榜单累计上榜条数与方案分布。 */
    @Test
    fun statsRecordSuccess() {
        val stats = AbacusWeightStats()
        val items = listOf(
            AbacusWeightItem("a", 0.5, 0.5),
            AbacusWeightItem("b", 0.9, 0.1)
        )
        stats.record(host.rank(items, AbacusWeightConfig(AbacusWeightScheme.RANGE_FIRST, 2)))
        val snap = stats.snapshot()
        assertEquals(1, snap.submissions)
        assertEquals(2, snap.rankedTotal)
        assertEquals(1, snap.successCount)
        assertEquals("RANGE_FIRST", snap.dominantScheme())
    }

    /** 空态：无提交时统计快照回落零值。 */
    @Test
    fun statsEmptyState() {
        val snap = AbacusWeightStats().snapshot()
        assertTrue(snap.isEmpty())
        assertEquals(0.0, snap.successRate, 1e-9)
        assertEquals(0.0, snap.averageTopScore, 1e-9)
    }

    /** 榜首依赖项：量程贡献高则返回“量程”。 */
    @Test
    fun leadingContributorRange() {
        val items = listOf(AbacusWeightItem("a", 0.9, 0.1))
        val result = host.rank(items, AbacusWeightConfig(AbacusWeightScheme.RANGE_FIRST, 1))
        assertEquals("量程", host.leadingContributor(result))
    }

    /** 方案权重之和恒为 1。 */
    @Test
    fun schemeWeightSumIsOne() {
        assertEquals(1.0, host.schemeWeightSum(AbacusWeightScheme.RANGE_FIRST), 1e-9)
        assertEquals(1.0, host.schemeWeightSum(AbacusWeightScheme.PRECISION_FIRST), 1e-9)
        assertEquals(1.0, host.schemeWeightSum(AbacusWeightScheme.BALANCED), 1e-9)
    }
}
