package io.legado.app.core.host.glossweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖排序方向、TopK 截断、两套方案切换、
 * 归一化除零保护、贡献占比分解、空态与幂等性。
 */
class GlossWeightHostTest {

    private val host = GlossWeightHost()
    private val stats = GlossWeightStats()

    private fun entry(id: String, gloss: Double, soot: Double) =
        GlossEntry(id = id, gloss = gloss, soot = soot)

    @Test
    fun `墨色高且耗烟低者排在最前`() {
        val entries = listOf(entry("b", 60.0, 60.0), entry("a", 90.0, 20.0))
        val result = host.rank(entries, WeightScheme.BALANCED, 10)
        assertEquals("a", result.entries.first().entry.id)
    }

    @Test
    fun `TopK 截断保留前若干名`() {
        val entries = listOf(
            entry("a", 90.0, 20.0),
            entry("b", 80.0, 40.0),
            entry("c", 60.0, 60.0)
        )
        val result = host.rank(entries, WeightScheme.BALANCED, 2)
        assertEquals(2, result.entries.size)
        assertEquals(2, result.topK)
    }

    @Test
    fun `空列表返回空结果不抛异常`() {
        val result = host.rank(emptyList<GlossEntry>(), WeightScheme.BALANCED, 5)
        assertTrue(result.entries.isEmpty())
        assertEquals(0, result.topK)
    }

    @Test
    fun `两套权重方案可切换`() {
        val entries = listOf(entry("a", 80.0, 30.0))
        val balanced = host.rank(entries, WeightScheme.BALANCED, 5)
        val saving = host.rank(entries, WeightScheme.SOOT_SAVING, 5)
        assertEquals(WeightScheme.BALANCED, balanced.scheme)
        assertEquals(WeightScheme.SOOT_SAVING, saving.scheme)
    }

    @Test
    fun `省烟方案下低耗烟条目反超高墨色条目`() {
        val entries = listOf(entry("a", 100.0, 60.0), entry("b", 60.0, 10.0))
        val balanced = host.rank(entries, WeightScheme.BALANCED, 5)
        val saving = host.rank(entries, WeightScheme.SOOT_SAVING, 5)
        // 均衡方案同分按编号升序，a 在前；省烟方案 b 得分反超
        assertEquals("a", balanced.entries.first().entry.id)
        assertEquals("b", saving.entries.first().entry.id)
    }

    @Test
    fun `墨色全部相同归一化不除零`() {
        val entries = listOf(entry("a", 70.0, 20.0), entry("b", 70.0, 40.0))
        val result = host.rank(entries, WeightScheme.BALANCED, 5)
        assertEquals(2, result.entries.size)
    }

    @Test
    fun `耗烟全部相同归一化不除零`() {
        val entries = listOf(entry("a", 60.0, 30.0), entry("b", 90.0, 30.0))
        val result = host.rank(entries, WeightScheme.BALANCED, 5)
        assertEquals(2, result.entries.size)
    }

    @Test
    fun `单条两段贡献占比之和为一`() {
        val entries = listOf(entry("a", 90.0, 20.0), entry("b", 60.0, 60.0))
        val result = host.rank(entries, WeightScheme.BALANCED, 5)
        for (item in result.entries) {
            assertEquals(1.0, item.glossShare + item.sootShare, 1e-9)
        }
    }

    @Test
    fun `K 超过列表长度收敛为全长`() {
        val entries = listOf(entry("a", 80.0, 30.0), entry("b", 60.0, 50.0))
        val result = host.rank(entries, WeightScheme.BALANCED, 100)
        assertEquals(2, result.entries.size)
        assertEquals(2, result.topK)
    }

    @Test
    fun `K 为零返回空列表`() {
        val entries = listOf(entry("a", 80.0, 30.0))
        val result = host.rank(entries, WeightScheme.BALANCED, 0)
        assertTrue(result.entries.isEmpty())
    }

    @Test
    fun `同一输入两次排序结果一致幂等`() {
        val entries = listOf(entry("a", 80.0, 30.0), entry("b", 60.0, 50.0))
        val first = host.rank(entries, WeightScheme.BALANCED, 5)
        val second = host.rank(entries, WeightScheme.BALANCED, 5)
        assertEquals(first.entries.map { it.entry.id }, second.entries.map { it.entry.id })
    }

    @Test
    fun `空表摘要均分零兜底`() {
        val summary = stats.summarize(RankResult(WeightScheme.BALANCED, emptyList(), 0))
        assertEquals(0, summary.count)
        assertEquals(0.0, summary.averageScore, 1e-9)
        assertEquals("", summary.bestId)
    }

    @Test
    fun `榜首条目编号回传`() {
        val entries = listOf(entry("a", 90.0, 20.0), entry("b", 60.0, 60.0))
        val summary = stats.summarize(host.rank(entries, WeightScheme.BALANCED, 5))
        assertEquals("a", summary.bestId)
    }

    @Test
    fun `均衡方案两段权重各半`() {
        assertEquals(0.5, WeightScheme.BALANCED.glossWeight, 1e-9)
        assertEquals(0.5, WeightScheme.BALANCED.sootWeight, 1e-9)
    }

    @Test
    fun `省烟方案省烟权重占七成`() {
        assertEquals(0.3, WeightScheme.SOOT_SAVING.glossWeight, 1e-9)
        assertEquals(0.7, WeightScheme.SOOT_SAVING.sootWeight, 1e-9)
        assertTrue(stats.favorsSoot(WeightScheme.SOOT_SAVING))
    }

    @Test
    fun `同分按编号次序稳定`() {
        val entries = listOf(entry("b", 80.0, 30.0), entry("a", 80.0, 30.0))
        val result = host.rank(entries, WeightScheme.BALANCED, 5)
        assertEquals("a", result.entries.first().entry.id)
    }

    @Test
    fun `贡献占比落在零到一区间`() {
        val entries = listOf(entry("a", 90.0, 20.0))
        val item = host.rank(entries, WeightScheme.BALANCED, 5).entries.first()
        assertTrue(item.glossShare in 0.0..1.0)
        assertTrue(item.sootShare in 0.0..1.0)
    }

    @Test
    fun `NaN 入参清洗后不崩溃`() {
        val entries = listOf(entry("a", Double.NaN, 20.0), entry("b", 60.0, Double.NaN))
        val result = host.rank(entries, WeightScheme.BALANCED, 5)
        assertEquals(2, result.entries.size)
    }

    @Test
    fun `分档阈值含等号名次回查与 TopK 判定`() {
        assertEquals(ScoreBand.EXCELLENT, host.scoreBand(0.7))
        assertEquals(ScoreBand.FAIR, host.scoreBand(0.4))
        assertEquals(ScoreBand.POOR, host.scoreBand(0.39))
        val entries = listOf(entry("a", 90.0, 20.0), entry("b", 60.0, 60.0))
        val result = host.rank(entries, WeightScheme.BALANCED, 2)
        assertTrue(host.findById(result, "a") != null)
        assertTrue(host.isWithinTopK(2, result))
        assertTrue(!host.isWithinTopK(3, result))
        assertEquals(1, host.entriesByBand(result, ScoreBand.EXCELLENT).size)
    }

    @Test
    fun `摘要均分集中度档位计数与平均量回查`() {
        val entries = listOf(entry("a", 90.0, 20.0), entry("b", 60.0, 60.0))
        val result = host.rank(entries, WeightScheme.BALANCED, 5)
        val summary = stats.summarize(result)
        assertEquals(0.5, stats.averageScore(entries, WeightScheme.BALANCED), 1e-9)
        assertEquals(1.0, stats.scoreConcentration(result), 1e-9)
        assertEquals(1, stats.excellentCount(summary))
        assertEquals(1, stats.poorCount(summary))
        assertEquals(0, stats.fairCount(summary))
        assertEquals(2, stats.bandCountTotal(summary))
        assertEquals(75.0, stats.averageGloss(entries), 1e-9)
        assertEquals(40.0, stats.averageSoot(entries), 1e-9)
    }
}
