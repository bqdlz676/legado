package io.legado.app.core.host.lacinghookweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序层单测：覆盖排序方向、两套方案、贡献分解、清洗兜底、幂等与空态。 */
class LacinghookWeightHostTest {

    private val host = LacinghookWeightHost()
    private val stats = LacinghookWeightStats()

    private fun sampleItems() = listOf(
        WeightItem(id = "a", patterns = 80, swapSeconds = 2.0),
        WeightItem(id = "b", patterns = 20, swapSeconds = 20.0),
        WeightItem(id = "c", patterns = 50, swapSeconds = 8.0)
    )

    @Test
    fun `排序结果按得分降序排列`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val scores = result.entries.map { it.score }
        assertEquals(scores, scores.sortedDescending())
    }

    @Test
    fun `纹样优先方案下高纹样条目优先入选`() {
        val items = listOf(
            WeightItem("high", 100, 100.0),
            WeightItem("low", 10, 1.0)
        )
        val result = host.rank(items, WeightScheme.PATTERN_FIRST, 1)
        assertEquals("high", result.topK.first().id)
    }

    @Test
    fun `均衡方案两段权重各半`() {
        assertEquals(0.5, WeightScheme.BALANCED.patternWeight, 0.0)
        assertEquals(0.5, WeightScheme.BALANCED.timeWeight, 0.0)
    }

    @Test
    fun `单条两段占比之和为一`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val entry = result.entries.first()
        assertEquals(1.0, entry.patternShare + entry.timeShare, 1e-9)
    }

    @Test
    fun `全体等值时归一化取中性不除零`() {
        val items = listOf(
            WeightItem("x", 30, 5.0),
            WeightItem("y", 30, 5.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertTrue(result.entries.all { it.patternShare.isFinite() })
        assertTrue(result.entries.all { it.timeShare.isFinite() })
    }

    @Test
    fun `空列表排序返回空结果不崩溃`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(result.entries.isEmpty())
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun `K 大于条目数时返回全部条目`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        assertEquals(3, result.topK.size)
    }

    @Test
    fun `负耗时被清洗为零`() {
        val items = listOf(WeightItem("z", 10, -4.0))
        val result = host.rank(items, WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.entries.first().rawSwapSeconds, 0.0)
    }

    @Test
    fun `NaN 耗时被清洗为零`() {
        val items = listOf(WeightItem("z", 10, Double.NaN))
        val result = host.rank(items, WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.entries.first().rawSwapSeconds, 0.0)
    }

    @Test
    fun `同一输入两次排序结果一致幂等`() {
        val first = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val second = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `同分按标识升序保证稳定`() {
        val items = listOf(
            WeightItem("b", 30, 5.0),
            WeightItem("a", 30, 5.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("a", result.entries.first().id)
    }

    @Test
    fun `两套方案 TopK 交集可计算`() {
        val balanced = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        val patternFirst = host.rank(sampleItems(), WeightScheme.PATTERN_FIRST, 2)
        assertTrue(stats.topKOverlap(balanced, patternFirst) >= 0)
    }

    @Test
    fun `高纹样低成本条目排在低纹样高成本之前`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals("a", result.entries.first().id)
    }

    @Test
    fun `排序条目标识与占比字段完整`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertTrue(result.topK.all { it.id.isNotBlank() })
        assertTrue(result.topK.all { it.patternShare in 0.0..1.0 })
    }

    @Test
    fun `K 为零时 TopK 为空`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 0)
        assertTrue(result.topK.isEmpty())
        assertEquals(3, result.totalCount)
    }

    @Test
    fun `空结果汇总不崩溃`() {
        val empty = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        val summary = stats.summarize(empty)
        assertEquals(0, summary.totalCount)
        assertEquals("", summary.bestId)
    }

    @Test
    fun `负纹样数被清洗为零`() {
        val items = listOf(WeightItem("n", -5, 3.0))
        val result = host.rank(items, WeightScheme.BALANCED, 1)
        assertEquals(0, result.entries.first().rawPatterns)
    }

    @Test
    fun `按标识反查名次未命中回负一`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(1, host.rankOf(result, "a"))
        assertEquals(-1, host.rankOf(result, "z"))
    }

    @Test
    fun `标识是否在 TopK 名单内`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertTrue(host.isInTopK(result, "a"))
        assertTrue(!host.isInTopK(result, "b"))
    }

    @Test
    fun `得分跨度等于最高减最低`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(stats.summarize(result).maxScore - stats.summarize(result).minScore, stats.scoreSpread(result), 1e-9)
    }

    @Test
    fun `空结果占比差距回零`() {
        val empty = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(0.0, stats.averageShareGap(empty), 1e-9)
    }

    @Test
    fun `三类主导计数之和等于条目数`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val summary = stats.summarize(result)
        assertEquals(3, summary.patternLedCount + summary.timeLedCount + summary.balancedCount)
    }

    @Test
    fun `全量条目数与结果同源`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(3, host.entryCount(result))
    }
}
