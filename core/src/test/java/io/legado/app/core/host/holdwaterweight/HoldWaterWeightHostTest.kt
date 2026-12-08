package io.legado.app.core.host.holdwaterweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序 Host/Stats 验收：覆盖排序、占比分解、方案切换、空态与幂等。 */
class HoldWaterWeightHostTest {

    private val host = HoldWaterWeightHost()
    private val stats = HoldWaterWeightStats()

    private fun sampleItems() = listOf(
        BucketScoreItem("甲桶", 0.9, 2.0),
        BucketScoreItem("乙桶", 0.6, 5.0),
        BucketScoreItem("丙桶", 0.8, 3.0),
    )

    @Test
    fun `非空清单排序成功且错误码 OK`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(WeightCode.OK, result.errorCode)
        assertEquals(3, result.ranked.size)
    }

    @Test
    fun `头名得分不低于其余各桶`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val top = result.ranked.first()
        for (bucket in result.ranked) {
            assertTrue(top.score >= bucket.score)
        }
    }

    @Test
    fun `排名序号从一起递增`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(1, result.ranked[0].rank)
        assertEquals(2, result.ranked[1].rank)
        assertEquals(3, result.ranked[2].rank)
    }

    @Test
    fun `两段贡献占比之和趋近一`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        for (bucket in result.ranked) {
            val sum = bucket.waterPartShare + bucket.woodPartShare
            assertTrue(sum <= 1.0 + 1e-9)
            assertTrue(sum >= 0.0)
        }
    }

    @Test
    fun `空清单返回空结果且落空清单码`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertEquals(WeightCode.ERR_EMPTY_LIST, result.errorCode)
        assertTrue(result.ranked.isEmpty())
    }

    @Test
    fun `盛水比为 NaN 按零分处理不炸`() {
        val items = listOf(BucketScoreItem("坏桶", Double.NaN, 2.0))
        val result = host.rank(items, WeightScheme.BALANCED, 1)
        assertEquals(WeightCode.OK, result.errorCode)
        assertEquals(0.0, result.ranked.first().waterScore, 1e-9)
    }

    @Test
    fun `耗木为无穷按最差段处理`() {
        val items = listOf(BucketScoreItem("坏桶", 0.7, Double.POSITIVE_INFINITY))
        val result = host.rank(items, WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.ranked.first().woodScore, 1e-9)
    }

    @Test
    fun `耗木全相等时省木段给中性半分`() {
        val items = listOf(
            BucketScoreItem("甲", 0.7, 4.0),
            BucketScoreItem("乙", 0.7, 4.0),
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(0.5, result.ranked.first().woodScore, 1e-9)
    }

    @Test
    fun `同一清单两次排序结果幂等相等`() {
        val first = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val second = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(first.ranked, second.ranked)
    }

    @Test
    fun `TopK 截取前两条`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        val top = host.topOf(result, 2)
        assertEquals(2, top.size)
    }

    @Test
    fun `TopK 非正返回空表`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertTrue(host.topOf(result, 0).isEmpty())
        assertTrue(host.topOf(result, -3).isEmpty())
    }

    @Test
    fun `TopK 大于清单长度返回全量`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        assertEquals(3, host.topOf(result, 10).size)
    }

    @Test
    fun `省木优先方案可独立排序`() {
        val result = host.rank(sampleItems(), WeightScheme.SAVE_WOOD, 3)
        assertEquals(WeightCode.OK, result.errorCode)
        assertTrue(result.ranked.first().score >= 0.0)
    }

    @Test
    fun `两套方案对照可比较头名`() {
        val balanced = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val saveWood = host.rank(sampleItems(), WeightScheme.SAVE_WOOD, 3)
        val comparison = stats.compareSchemes(balanced, saveWood)
        assertTrue(comparison.balancedTopName.isNotEmpty())
        assertEquals(comparison.balancedTopName, comparison.saveWoodTopName)
    }

    @Test
    fun `空结果统计回退零值不抛异常`() {
        val empty = WeightResult(emptyList(), WeightScheme.BALANCED, 0, WeightCode.ERR_EMPTY_LIST, "空")
        val summary = stats.summarize(empty)
        assertEquals(0, summary.totalCount)
        assertEquals(0.0, summary.topGap, 1e-9)
    }

    @Test
    fun `汇总均值与头名分差可算`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val summary = stats.summarize(result)
        assertEquals(3, summary.totalCount)
        assertTrue(summary.topGap >= 0.0)
        assertTrue(summary.averageScore > 0.0)
    }

    @Test
    fun `同分时按桶名升序保证确定并列`() {
        val items = listOf(
            BucketScoreItem("乙", 0.5, 3.0),
            BucketScoreItem("甲", 0.5, 3.0),
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        // 同分按桶名字典序升序（Host.kt:51-53）：乙 U+4E59 < 甲 U+7532，乙在前
        assertEquals("乙", result.ranked.first().name)
    }

    // 对账 · 桶名清单按排名顺序；中位得分取中间一档。
    @Test
    fun `ranked names order and median score`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(listOf("甲桶", "丙桶", "乙桶"), stats.rankedNames(result))
        assertEquals(result.ranked[1].score, stats.medianScore(result), 1e-9)
    }

    // 对账 · 头名末名得分差与头名得分回查。
    @Test
    fun `score spread and top score`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val summary = stats.summarize(result)
        assertEquals(0.95, summary.topScore, 1e-9)
        assertEquals(0.65, stats.scoreSpread(result), 1e-9)
    }
}
