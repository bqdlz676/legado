package io.legado.app.core.host.figurineweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序主管测试：覆盖两套方案、TopK、贡献分解、非法过滤、除零保护与幂等。
 */
class FigurineWeightHostTest {

    private val host = FigurineWeightHost()

    private fun sampleItems(): List<WeightItem> {
        return listOf(
            WeightItem("a", "陶俑甲", 0.90, 5.0),
            WeightItem("b", "陶俑乙", 0.60, 1.0),
            WeightItem("c", "陶俑丙", 0.75, 3.0)
        )
    }

    @Test
    fun `均衡方案返回完整名次表`() {
        val ranking = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(3, ranking.validCount)
        assertEquals(0, ranking.invalidCount)
        assertEquals(3, ranking.records.size)
    }

    @Test
    fun `成品优先方案返回完整名次表`() {
        val ranking = host.rank(sampleItems(), WeightScheme.YIELD_FIRST, 2)
        assertEquals(3, ranking.validCount)
        assertEquals(WeightScheme.YIELD_FIRST, ranking.scheme)
    }

    @Test
    fun `TopK 截取条数与请求一致`() {
        val ranking = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(2, ranking.topK.size)
    }

    @Test
    fun `TopK 超出合法条数收敛为全表`() {
        val ranking = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        assertEquals(3, ranking.topK.size)
    }

    @Test
    fun `名次从一起连续编号`() {
        val ranking = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(1, ranking.records.first().rank)
        assertEquals(3, ranking.records.last().rank)
    }

    @Test
    fun `每条记录含两段贡献分解`() {
        val ranking = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        for (record in ranking.records) {
            assertTrue(record.yieldContrib >= 0.0)
            assertTrue(record.hourContrib >= 0.0)
            assertTrue(record.score >= 0.0)
        }
    }

    @Test
    fun `贡献占比之和接近一`() {
        val ranking = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        for (record in ranking.records) {
            val sum = record.yieldShare + record.hourShare
            assertTrue(sum in 0.999..1.001)
        }
    }

    @Test
    fun `空列表返回空名次表不抛异常`() {
        val ranking = host.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertEquals(0, ranking.validCount)
        assertTrue(ranking.records.isEmpty())
        assertTrue(ranking.topK.isEmpty())
    }

    @Test
    fun `NaN 成品率计入非法条目`() {
        val items = listOf(WeightItem("x", "坏俑", Double.NaN, 2.0))
        val ranking = host.rank(items, WeightScheme.BALANCED, 5)
        assertEquals(0, ranking.validCount)
        assertEquals(1, ranking.invalidCount)
    }

    @Test
    fun `成品率越界计入非法条目`() {
        val items = listOf(WeightItem("x", "超率俑", 1.4, 2.0))
        val ranking = host.rank(items, WeightScheme.BALANCED, 5)
        assertEquals(1, ranking.invalidCount)
    }

    @Test
    fun `负工时计入非法条目`() {
        val items = listOf(WeightItem("x", "负工俑", 0.8, -2.0))
        val ranking = host.rank(items, WeightScheme.BALANCED, 5)
        assertEquals(1, ranking.invalidCount)
    }

    @Test
    fun `高工时低成品的条目排在后面`() {
        val items = listOf(
            WeightItem("slow", "慢工俑", 0.50, 9.0),
            WeightItem("fast", "快工俑", 0.80, 1.0)
        )
        val ranking = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("fast", ranking.records.first().id)
        assertEquals("slow", ranking.records.last().id)
    }

    @Test
    fun `全零工时通过除零保护不抛异常`() {
        val items = listOf(
            WeightItem("z1", "零工一", 0.7, 0.0),
            WeightItem("z2", "零工二", 0.5, 0.0)
        )
        val ranking = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(2, ranking.validCount)
        assertTrue(ranking.records.all { it.hourContrib == 0.0 })
    }

    @Test
    fun `同批两次排序一致具备幂等性`() {
        val first = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val second = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(first.records.map { it.id }, second.records.map { it.id })
    }

    @Test
    fun `两套方案对照各出一张名次表`() {
        val stats = FigurineWeightStats()
        val compare = stats.compareSchemes(sampleItems(), 2)
        assertEquals(2, compare.size)
        assertTrue(compare.containsKey(WeightScheme.BALANCED))
        assertTrue(compare.containsKey(WeightScheme.YIELD_FIRST))
    }

    @Test
    fun `空批汇总返回零值不抛异常`() {
        val stats = FigurineWeightStats()
        val empty = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        val summary = stats.summarize(empty)
        assertEquals(0, summary.valid)
        assertEquals(0.0, summary.avgScore, 1e-9)
    }

    @Test
    fun `名次取回拆解文案与方案标签说明`() {
        val ranking = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals("陶俑乙", host.recordAt(ranking, 1)!!.name)
        assertEquals(null, host.recordAt(ranking, 9))
        assertTrue(host.breakdownText(host.recordAt(ranking, 1)!!).contains("成品段"))
        assertEquals("均衡方案", host.schemeLabel(WeightScheme.BALANCED))
        assertEquals(2, host.schemeDescriptions().size)
    }

    @Test
    fun `汇总均分中位最低分数线主导段与档位`() {
        val stats = FigurineWeightStats()
        val ranking = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        val summary = stats.summarize(ranking)
        assertEquals(0.575, summary.avgScore, 1e-9)
        assertEquals(0.575, stats.medianScore(ranking), 1e-9)
        assertEquals(0.45, stats.lowestScore(ranking), 1e-9)
        assertEquals(0.575, summary.topThreshold, 1e-9)
        assertEquals("成品段主导", stats.dominantSegment(ranking))
        assertEquals(listOf("陶俑乙", "陶俑丙"), stats.topNames(ranking, 2))
        val bands = stats.scoreBands(ranking)
        assertEquals(1, bands["高"])
        assertEquals(2, bands["中"])
        assertEquals(0, bands["低"])
        assertEquals(2, stats.aboveAverage(ranking).size)
        assertEquals(1.125, stats.contributionTotals(ranking).first, 1e-9)
        assertEquals(0.60, stats.contributionTotals(ranking).second, 1e-9)
        assertEquals(listOf("b", "c", "a"), stats.rankedIds(ranking))
        assertEquals(3, stats.validSize(ranking))
    }
}
