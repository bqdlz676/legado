package io.legado.app.core.host.charcoalwweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖两套方案、TopK、贡献分解、非法剔除、幂等与统计复检。
 */
class WeightHostTest {

    private val host = WeightHost()
    private val stats = WeightStats()

    private fun samples(): List<KilnBatch> = listOf(
        KilnBatch("A", 28.0, 100.0),
        KilnBatch("B", 20.0, 100.0),
        KilnBatch("C", 30.0, 120.0),
    )

    @Test
    fun `均衡方案排序成功`() {
        val result = host.rank(samples(), WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.OK, result.status)
        assertEquals(3, result.total)
    }

    @Test
    fun `条目按综合分降序`() {
        val result = host.rank(samples(), WeightScheme.BALANCED, 3)
        val scores = result.entries.map { it.score }
        assertEquals(scores, scores.sortedDescending())
    }

    @Test
    fun `综合分落在零到一`() {
        val result = host.rank(samples(), WeightScheme.BALANCED, 3)
        assertTrue(result.entries.all { it.score in 0.0..1.0 })
    }

    @Test
    fun `两段贡献占比之和为一`() {
        val result = host.rank(samples(), WeightScheme.BALANCED, 3)
        assertTrue(result.entries.all {
            kotlin.math.abs(it.charcoalShare + it.woodShare - 1.0) <= 1e-9
        })
    }

    @Test
    fun `TopK 条数按参数钳制`() {
        val result = host.rank(samples(), WeightScheme.BALANCED, 2)
        assertEquals(2, result.topK.size)
    }

    @Test
    fun `出炭优先方案权重生效`() {
        val result = host.rank(samples(), WeightScheme.CHARCOAL_FIRST, 3)
        assertEquals(WeightScheme.CHARCOAL_FIRST.label, result.scheme.label)
        assertTrue(result.entries.first().charcoalShare >= result.entries.first().woodShare)
    }

    @Test
    fun `空批次判空`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.ERR_EMPTY, result.status)
        assertTrue(result.entries.isEmpty())
    }

    @Test
    fun `负炭批次被剔除并留码`() {
        val batches = samples() + KilnBatch("D", -5.0, 100.0)
        val result = host.rank(batches, WeightScheme.BALANCED, 5)
        assertEquals(WeightCode.ERR_BATCH, result.status)
        assertEquals(3, result.total)
    }

    @Test
    fun `NaN 批次被剔除`() {
        val batches = samples() + KilnBatch("E", Double.NaN, 100.0)
        val result = host.rank(batches, WeightScheme.BALANCED, 5)
        assertEquals(WeightCode.ERR_BATCH, result.status)
    }

    @Test
    fun `无穷大批数被剔除`() {
        val batches = samples() +
            KilnBatch("P", Double.POSITIVE_INFINITY, 100.0) +
            KilnBatch("Q", Double.NEGATIVE_INFINITY, 100.0)
        val result = host.rank(batches, WeightScheme.BALANCED, 5)
        assertEquals(WeightCode.ERR_BATCH, result.status)
        assertEquals(3, result.total)
    }

    @Test
    fun `零耗柴不崩溃`() {
        val batches = listOf(KilnBatch("F", 20.0, 0.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 1)
        assertEquals(1, result.total)
        assertNotNull(result.entries.first())
    }

    @Test
    fun `零出炭不崩溃`() {
        val batches = listOf(KilnBatch("G", 0.0, 100.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 1)
        assertEquals(1, result.total)
    }

    @Test
    fun `同分按编号升序`() {
        val batches = listOf(KilnBatch("Z", 20.0, 100.0), KilnBatch("A", 20.0, 100.0))
        val result = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals("A", result.entries.first().id)
    }

    @Test
    fun `直取前列返回条目表`() {
        val top = host.topOnly(samples(), WeightScheme.BALANCED, 1)
        assertEquals(1, top.size)
    }

    @Test
    fun `两方案头名可比较`() {
        val a = host.rank(samples(), WeightScheme.BALANCED, 3)
        val b = host.rank(samples(), WeightScheme.CHARCOAL_FIRST, 3)
        val comparison = stats.compareSchemes(a, b)
        assertTrue(comparison.sameTop || comparison.topA != comparison.topB)
    }

    @Test
    fun `空结果均分为零`() {
        val empty = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(0.0, stats.averageScore(empty), 1e-9)
    }

    @Test
    fun `出炭率最高编号可查`() {
        val result = host.rank(samples(), WeightScheme.BALANCED, 3)
        assertEquals("A", stats.bestRateId(result))
    }

    @Test
    fun `占比偏差接近零`() {
        val result = host.rank(samples(), WeightScheme.BALANCED, 3)
        assertTrue(stats.shareDrift(result) <= 1e-9)
    }

    @Test
    fun `名次连续从一开始`() {
        val result = host.rank(samples(), WeightScheme.BALANCED, 3)
        assertTrue(stats.ranksContinuous(result))
    }

    @Test
    fun `两套方案权重互补`() {
        assertTrue(stats.schemeBalanced(WeightScheme.BALANCED))
        assertTrue(stats.schemeBalanced(WeightScheme.CHARCOAL_FIRST))
    }

    @Test
    fun `排序幂等两次一致`() {
        val first = host.rank(samples(), WeightScheme.BALANCED, 3)
        val second = host.rank(samples(), WeightScheme.BALANCED, 3)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `有限柴炭比均值可算`() {
        val result = host.rank(samples(), WeightScheme.BALANCED, 3)
        assertTrue(stats.averageRatio(result) > 0.0)
    }

    @Test
    fun `非法批次数可统计`() {
        val batches = samples() + KilnBatch("H", -1.0, -2.0)
        assertEquals(1, host.invalidCount(batches))
    }

    @Test
    fun `直算出炭率遇 Inf 返回零`() {
        assertEquals(0.0, host.rateOf(KilnBatch("X", Double.POSITIVE_INFINITY, 100.0)), 1e-9)
        assertEquals(0.0, host.rateOf(KilnBatch("Y", 20.0, Double.NEGATIVE_INFINITY)), 1e-9)
        assertEquals(0.0, host.rateOf(KilnBatch("Z", Double.NaN, 100.0)), 1e-9)
    }
}
