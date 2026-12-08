package io.legado.app.core.host.strikeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序 Host 测试（JUnit4）。
 * 覆盖：正常排序、归一化、贡献分解、TopK、同分确定性、非法入参、空态、
 * 等值归属、幂等、双方案对照。
 */
class StrikeWeightHostTest {

    private fun sampleItems() = listOf(
        StrikeWeightItem("x", 95.0, 400.0),
        StrikeWeightItem("y", 70.0, 250.0),
        StrikeWeightItem("z", 50.0, 100.0)
    )

    @Test
    fun `均衡方案排序得分非递增`() {
        val r = StrikeWeightHost.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertTrue(StrikeWeightStats.isMonotonic(r))
        assertEquals(3, r.entries.size)
    }

    @Test
    fun `同响度下耗铜低者排名靠前`() {
        val items = listOf(
            StrikeWeightItem("heavy", 80.0, 300.0),
            StrikeWeightItem("light", 80.0, 120.0)
        )
        val r = StrikeWeightHost.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("light", r.entries.first().itemId)
    }

    @Test
    fun `响度归一满分落到一`() {
        assertEquals(1.0, StrikeWeightHost.normalizeLoud(100.0), 1e-9)
        assertEquals(0.0, StrikeWeightHost.normalizeLoud(0.0), 1e-9)
    }

    @Test
    fun `省铜度归一最省为一最费为零`() {
        val scores = StrikeWeightHost.copperScores(sampleItems())
        assertEquals(1.0, scores["z"] ?: -1.0, 1e-9)
        assertEquals(0.0, scores["x"] ?: -1.0, 1e-9)
    }

    @Test
    fun `逐条贡献两段占比闭合到一`() {
        val r = StrikeWeightHost.rank(sampleItems(), WeightScheme.BALANCED, 3)
        for (e in r.entries) {
            assertTrue(StrikeWeightHost.sharesClosed(e))
        }
    }

    @Test
    fun `TopK 条数不超过 K`() {
        val r = StrikeWeightHost.rank(sampleItems(), WeightScheme.SAVE_COPPER, 2)
        assertEquals(2, r.topK.size)
        assertEquals(2, StrikeWeightStats.summarize(r).topIds.size)
    }

    @Test
    fun `同分按标识升序保证结果确定`() {
        val items = listOf(
            StrikeWeightItem("b", 80.0, 200.0),
            StrikeWeightItem("a", 80.0, 200.0)
        )
        val r = StrikeWeightHost.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("a", r.entries.first().itemId)
        assertEquals("b", r.entries[1].itemId)
    }

    @Test
    fun `响度为 NaN 的条目被剔除`() {
        val items = listOf(StrikeWeightItem("n", Double.NaN, 100.0))
        val r = StrikeWeightHost.rank(items, WeightScheme.BALANCED, 3)
        assertTrue(r.entries.isEmpty())
        assertEquals(listOf("n"), r.excluded)
    }

    @Test
    fun `耗铜为负的条目被剔除`() {
        val items = listOf(StrikeWeightItem("neg", 80.0, -10.0))
        val r = StrikeWeightHost.rank(items, WeightScheme.BALANCED, 3)
        assertTrue(r.entries.isEmpty())
    }

    @Test
    fun `响度超满分的条目被剔除`() {
        val items = listOf(StrikeWeightItem("hot", 120.0, 100.0))
        val r = StrikeWeightHost.rank(items, WeightScheme.BALANCED, 3)
        assertTrue(r.entries.isEmpty())
    }

    // 紧邻响度上界外第一值：100.01 > LOUD_MAX=100.0，越出闭区间，剔除。
    @Test
    fun `紧邻响度上界外条目被剔除`() {
        val items = listOf(StrikeWeightItem("over", 100.01, 100.0))
        val r = StrikeWeightHost.rank(items, WeightScheme.BALANCED, 3)
        assertTrue(r.entries.isEmpty())
        assertEquals(listOf("over"), r.excluded)
    }

    // 紧邻响度下界外第一值：-0.01 < LOUD_MIN=0.0，越出闭区间，剔除。
    @Test
    fun `紧邻响度下界外条目被剔除`() {
        val items = listOf(StrikeWeightItem("under", -0.01, 100.0))
        val r = StrikeWeightHost.rank(items, WeightScheme.BALANCED, 3)
        assertTrue(r.entries.isEmpty())
        assertEquals(listOf("under"), r.excluded)
    }

    // 边界值恰好等于响度下限 0.0 与上限 100.0：判定式为 `< LOUD_MIN || > LOUD_MAX`（Host:18-20），
    // 等于边界不命中；手算：两条均合法、耗铜均为 0（range=0，省铜度记 1.0），不进剔除表。
    @Test
    fun `响度边界 0 与 100 均为合法条目`() {
        val items = listOf(
            StrikeWeightItem("lo", 0.0, 0.0),
            StrikeWeightItem("hi", 100.0, 0.0)
        )
        val r = StrikeWeightHost.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(2, r.entries.size)
        assertTrue(r.excluded.isEmpty())
        assertEquals(1.0, StrikeWeightHost.normalizeLoud(100.0), 1e-9)
        assertEquals(0.0, StrikeWeightHost.normalizeLoud(0.0), 1e-9)
    }

    // 边界值耗铜恰好为 0：判定式为 `copperG < 0.0`（Host:21），等于 0 合法；
    // 手算：条目不被剔除，进入排序表。
    @Test
    fun `耗铜为零的条目合法不剔除`() {
        val items = listOf(StrikeWeightItem("free", 80.0, 0.0))
        val r = StrikeWeightHost.rank(items, WeightScheme.BALANCED, 3)
        assertEquals(1, r.entries.size)
        assertTrue(r.excluded.isEmpty())
    }

    @Test
    fun `空列表返回空结果且不抛异常`() {
        val r = StrikeWeightHost.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertTrue(r.entries.isEmpty())
        assertTrue(r.topK.isEmpty())
        val stats = StrikeWeightStats.summarize(r)
        assertEquals(0, stats.entryCount)
        assertEquals(0.0, StrikeWeightStats.closedRate(stats), 1e-9)
    }

    @Test
    fun `全批耗铜相等时省铜度统一记一`() {
        val items = listOf(
            StrikeWeightItem("p", 80.0, 200.0),
            StrikeWeightItem("q", 60.0, 200.0)
        )
        val scores = StrikeWeightHost.copperScores(items)
        assertEquals(1.0, scores["p"] ?: -1.0, 1e-9)
        assertEquals(1.0, scores["q"] ?: -1.0, 1e-9)
    }

    @Test
    fun `两套方案权重之和均为一`() {
        for (s in WeightScheme.values()) {
            assertEquals(1.0, s.loudWeight + s.copperWeight, 1e-9)
        }
    }

    @Test
    fun `同一批条目两次排序一致即幂等`() {
        val a = StrikeWeightHost.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val b = StrikeWeightHost.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(a.entries.map { it.itemId }, b.entries.map { it.itemId })
    }

    @Test
    fun `双方案对照返回均衡与省铜两份结果`() {
        val (balanced, saving) = StrikeWeightHost.compare(sampleItems(), 2)
        assertEquals(WeightScheme.BALANCED, balanced.scheme)
        assertEquals(WeightScheme.SAVE_COPPER, saving.scheme)
        assertTrue(StrikeWeightStats.overlap(balanced, saving) >= 0)
    }

    @Test
    fun `统计层均值与闭合计数`() {
        val r = StrikeWeightHost.rank(sampleItems(), WeightScheme.SAVE_COPPER, 3)
        val stats = StrikeWeightStats.summarize(r)
        assertEquals(3, stats.entryCount)
        assertEquals(3, stats.closedCount)
        assertTrue(stats.avgScore >= 0.0)
        assertTrue(stats.avgLoudShare >= 0.0)
    }

    @Test
    fun `空标识条目被剔除`() {
        val items = listOf(StrikeWeightItem("  ", 80.0, 100.0))
        val r = StrikeWeightHost.rank(items, WeightScheme.BALANCED, 3)
        assertTrue(r.entries.isEmpty())
    }

    @Test
    fun `rankOf returns rank for known and minus one for unknown`() {
        val r = StrikeWeightHost.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(1, StrikeWeightHost.rankOf(r, "z"))
        assertEquals(-1, StrikeWeightHost.rankOf(r, "ghost"))
    }

    @Test
    fun `copperTotal sums only valid entries`() {
        val items = listOf(
            StrikeWeightItem("x", 95.0, 400.0),
            StrikeWeightItem("bad", Double.NaN, 999.0),
        )
        assertEquals(400.0, StrikeWeightHost.copperTotal(items), 1e-9)
    }

    @Test
    fun `avgLoudness averages valid entries and zero on empty`() {
        assertEquals(215.0 / 3.0, StrikeWeightHost.avgLoudness(sampleItems()), 1e-9)
        assertEquals(0.0, StrikeWeightHost.avgLoudness(emptyList()), 1e-9)
    }
}
