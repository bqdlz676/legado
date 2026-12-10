package io.legado.app.core.host.patternrepeatweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * patternrepeatweight 单测：两套方案排序、TopK、贡献分解、脏值钳制、稳定幂等与空榜。
 */
class PatternRepeatWeightHostTest {

    private val host = PatternRepeatWeightHost()
    private val stats = PatternRepeatWeightStats()

    private fun sampleItems(): List<WeightItem> = listOf(
        WeightItem("A", repeatRate = 0.9, workHours = 10.0),
        WeightItem("B", repeatRate = 0.5, workHours = 20.0),
        WeightItem("C", repeatRate = 0.2, workHours = 5.0)
    )

    @Test
    fun `均衡方案工时偏高的条目居首`() {
        val outcome = host.rank(sampleItems(), scheme = WeightScheme.BALANCED)
        assertEquals(WeightCode.OK, outcome.code)
        assertEquals("B", outcome.entries.first().id)
        assertEquals(3, outcome.entries.size)
    }

    @Test
    fun `花纹优先方案高重复率条目居首`() {
        val outcome = host.rank(sampleItems(), scheme = WeightScheme.PATTERN_FIRST)
        assertEquals("A", outcome.entries.first().id)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val outcome = host.rank(sampleItems(), topK = 2)
        assertEquals(2, outcome.entries.size)
    }

    @Test
    fun `K 为零取全部条目`() {
        val outcome = host.rank(sampleItems(), topK = 0)
        assertEquals(3, outcome.entries.size)
    }

    @Test
    fun `每条贡献分解之和等于总分`() {
        val outcome = host.rank(sampleItems())
        assertTrue(stats.decompositionBalanced(outcome))
    }

    @Test
    fun `花纹段贡献等于权重乘重复率`() {
        val outcome = host.rank(sampleItems(), scheme = WeightScheme.BALANCED)
        val a = outcome.entries.first { it.id == "A" }
        assertEquals(0.5 * 0.9, a.repeatContrib, 1e-9)
    }

    @Test
    fun `工时段贡献等于权重乘归一化工时`() {
        val outcome = host.rank(sampleItems(), scheme = WeightScheme.BALANCED)
        val b = outcome.entries.first { it.id == "B" }
        assertEquals(0.5 * 1.0, b.workContrib, 1e-9)
    }

    @Test
    fun `空列表返回空榜错误码不抛异常`() {
        val outcome = host.rank(emptyList())
        assertEquals(WeightCode.ERR_EMPTY, outcome.code)
        assertTrue(outcome.entries.isEmpty())
    }

    @Test
    fun `重复率超上限钳到一并计入无效`() {
        val items = listOf(WeightItem("X", repeatRate = 1.8, workHours = 4.0))
        val outcome = host.rank(items)
        assertEquals(1, outcome.invalidCount)
        assertEquals(1.0, outcome.entries.first().repeatContrib / WeightScheme.BALANCED.wRepeat, 1e-9)
    }

    @Test
    fun `工时为 NaN 钳到零`() {
        val items = listOf(WeightItem("Y", repeatRate = 0.6, workHours = Double.NaN))
        val outcome = host.rank(items)
        assertEquals(1, outcome.invalidCount)
        assertEquals(0.0, outcome.entries.first().workContrib, 1e-9)
    }

    @Test
    fun `负工时钳到零`() {
        val items = listOf(WeightItem("Z", repeatRate = 0.6, workHours = -8.0))
        val outcome = host.rank(items)
        assertEquals(1, outcome.invalidCount)
        assertEquals(0.0, outcome.entries.first().workContrib, 1e-9)
    }

    @Test
    fun `工时含正无穷钳到零`() {
        val items = listOf(WeightItem("Y", repeatRate = 0.6, workHours = Double.POSITIVE_INFINITY))
        val outcome = host.rank(items)
        assertEquals(1, outcome.invalidCount)
        assertEquals(0.0, outcome.entries.first().workContrib, 1e-9)
    }

    @Test
    fun `工时含负无穷钳到零`() {
        val items = listOf(WeightItem("Y", repeatRate = 0.6, workHours = Double.NEGATIVE_INFINITY))
        val outcome = host.rank(items)
        assertEquals(1, outcome.invalidCount)
        assertEquals(0.0, outcome.entries.first().workContrib, 1e-9)
    }

    @Test
    fun `并列时按 id 升序兜底排序稳定`() {
        val items = listOf(
            WeightItem("b", repeatRate = 0.5, workHours = 10.0),
            WeightItem("a", repeatRate = 0.5, workHours = 10.0)
        )
        val first = host.rank(items)
        val second = host.rank(items)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
        assertEquals("a", first.entries.first().id)
    }

    @Test
    fun `两套方案权重和均为一`() {
        assertEquals(1.0, WeightScheme.BALANCED.weightSum(), 1e-9)
        assertEquals(1.0, WeightScheme.PATTERN_FIRST.weightSum(), 1e-9)
    }

    @Test
    fun `批次最大工时归一为一`() {
        val outcome = host.rank(sampleItems(), scheme = WeightScheme.BALANCED)
        val b = outcome.entries.first { it.id == "B" }
        assertEquals(1.0, b.workContrib / WeightScheme.BALANCED.wWork, 1e-9)
    }

    @Test
    fun `空榜统计返回零值外壳`() {
        val empty = host.rank(emptyList())
        val summary = stats.summarize(empty)
        assertEquals(0, summary.count)
        assertEquals("", summary.top1Id)
    }

    @Test
    fun `validation helpers and usable count`() {
        assertTrue(host.repeatRateValid(WeightItem("A", 0.9, 10.0)))
        assertTrue(host.hoursValid(WeightItem("A", 0.9, 10.0)))
        assertTrue(host.itemUsable(WeightItem("A", 0.9, 10.0)))
        assertTrue(!host.hoursValid(WeightItem("Y", 0.6, -1.0)))
        assertTrue(!host.itemUsable(WeightItem("X", 1.8, 4.0)))

        assertEquals(3, host.usableCount(sampleItems()))
        val dirty = listOf(
            WeightItem("X", 1.8, 4.0),
            WeightItem("Y", 0.6, -1.0)
        )
        assertEquals(listOf("X", "Y"), host.invalidItemIds(dirty))
        assertEquals(20.0, host.batchMaxHours(sampleItems()), 1e-9)
    }

    @Test
    fun `threshold scheme ids shares`() {
        val outcome = host.rank(sampleItems(), scheme = WeightScheme.BALANCED)
        assertTrue(host.entriesAboveThreshold(outcome, 0.5).isNotEmpty())
        assertEquals(listOf("B", "A", "C"), host.rankedIds(outcome))
        assertEquals(2, host.schemeCount())
        assertEquals(WeightScheme.PATTERN_FIRST, host.schemeByCode("pattern_first"))
        assertEquals(WeightScheme.BALANCED, host.schemeByCode("unknown"))
        assertEquals(2, host.compareSchemes(sampleItems(), 2).size)

        val a = outcome.entries.first { it.id == "A" }
        assertEquals(0.45 / 0.7, a.repeatShare(), 1e-6)
        assertEquals(0.25 / 0.7, a.workShare(), 1e-6)
    }
}
