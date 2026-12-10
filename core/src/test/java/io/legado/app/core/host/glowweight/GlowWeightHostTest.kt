package io.legado.app.core.host.glowweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序 Host/Stats 单测：覆盖两套方案、TopK、贡献分解与空表兜底。
 */
class GlowWeightHostTest {

    private val host = GlowWeightHost()
    private val stats = GlowWeightStats()

    private val lamps = listOf(
        GlowLamp("甲", 0.8, 0.6),
        GlowLamp("乙", 0.4, 0.2),
        GlowLamp("丙", 0.6, 0.9)
    )

    @Test
    fun `均衡方案排序结果非空且名次连续`() {
        val entries = host.rank(lamps, WeightScheme.BALANCED)
        assertEquals(3, entries.size)
        assertEquals(listOf(1, 2, 3), entries.map { it.rank })
    }

    @Test
    fun `透光率高者在均衡方案排前`() {
        val pair = listOf(
            GlowLamp("暗", 0.2, 0.5),
            GlowLamp("亮", 0.9, 0.5)
        )
        val top = host.rank(pair, WeightScheme.BALANCED).first()
        assertEquals("亮", top.lamp.label)
    }

    @Test
    fun `省纸方案优先低耗纸灯盏`() {
        val pair = listOf(
            GlowLamp("费纸", 0.7, 0.9),
            GlowLamp("省纸", 0.7, 0.1)
        )
        val top = host.rank(pair, WeightScheme.PAPER_SAVING).first()
        assertEquals("省纸", top.lamp.label)
    }

    @Test
    fun `TopK 条数不超过请求值`() {
        val top = host.topK(lamps, WeightScheme.BALANCED, 2)
        assertEquals(2, top.size)
    }

    @Test
    fun `TopK 请求零返回空表`() {
        assertTrue(host.topK(lamps, WeightScheme.BALANCED, 0).isEmpty())
    }

    @Test
    fun `TopK 超过灯盏数返回全量`() {
        assertEquals(3, host.topK(lamps, WeightScheme.BALANCED, 10).size)
    }

    @Test
    fun `每条贡献两段占比和约为一`() {
        host.rank(lamps, WeightScheme.BALANCED).forEach { entry ->
            assertTrue(stats.sharesCoherent(entry))
        }
    }

    @Test
    fun `空灯盏表返回空排序`() {
        assertTrue(host.rank(emptyList(), WeightScheme.BALANCED).isEmpty())
    }

    @Test
    fun `单盏灯两段占比各半`() {
        val entry = host.rank(listOf(GlowLamp("独", 0.5, 0.5)), WeightScheme.BALANCED).first()
        assertEquals(0.5, entry.lightShare, 1e-9)
        assertEquals(0.5, entry.paperShare, 1e-9)
    }

    @Test
    fun `全表同值不除零按中位归一`() {
        val same = listOf(
            GlowLamp("一", 0.5, 0.5),
            GlowLamp("二", 0.5, 0.5)
        )
        val entries = host.rank(same, WeightScheme.BALANCED)
        entries.forEach { assertTrue(it.score in 0.0..1.0) }
    }

    @Test
    fun `方案可按名称反查未知名回落均衡`() {
        assertEquals(WeightScheme.BALANCED, WeightScheme.byName("不存在"))
        assertEquals(WeightScheme.PAPER_SAVING, WeightScheme.byName("省纸优先"))
    }

    @Test
    fun `非有限透光与耗纸不抛异常`() {
        val bad = listOf(
            GlowLamp("坏", Double.NaN, Double.POSITIVE_INFINITY),
            GlowLamp("好", 0.6, 0.4)
        )
        val entries = host.rank(bad, WeightScheme.BALANCED)
        assertEquals(2, entries.size)
    }

    @Test
    fun `排序标签一一对应无重复名次`() {
        val entries = host.rank(lamps, WeightScheme.PAPER_SAVING)
        assertEquals(entries.map { it.lamp.label }.toSet().size, entries.size)
    }

    @Test
    fun `汇总榜首标识取第一名`() {
        val summary = stats.summarize(lamps, WeightScheme.BALANCED)
        assertEquals(3, summary.lampCount)
        assertTrue(summary.topLabel in lamps.map { it.label })
    }

    @Test
    fun `两方案榜首稳定性可判定`() {
        val stable = stats.topStable(lamps)
        assertFalse(stable)
    }

    @Test
    fun `方案间名次翻转条数可统计`() {
        val flipped = stats.flippedCount(lamps)
        assertTrue(flipped in 0..3)
    }

    @Test
    fun `同一方案重复排序结果一致幂等`() {
        val a = host.rank(lamps, WeightScheme.BALANCED).map { it.lamp.label }
        val b = host.rank(lamps, WeightScheme.BALANCED).map { it.lamp.label }
        assertEquals(a, b)
    }

    @Test
    fun `候选双阈值边界含等号入选率回查`() {
        assertEquals(2, stats.eligibleCount(lamps))
        assertEquals(2.0 / 3.0, stats.eligibleRatio(lamps), 1e-9)
        val boundary = listOf(GlowLamp("贴线", 0.3, 0.8))
        assertEquals(1, stats.eligibleCount(boundary))
        val overPaper = listOf(GlowLamp("超纸", 0.3, 0.81))
        assertEquals(0, stats.eligibleCount(overPaper))
        assertEquals(1, host.eligibleTopK(lamps, WeightScheme.BALANCED, 1).size)
    }

    @Test
    fun `分段分布首尾差平均名次与视图一致回查`() {
        val dist = stats.bandDistribution(lamps, WeightScheme.BALANCED)
        assertEquals(1, dist[ScoreBand.HIGH])
        assertEquals(1, dist[ScoreBand.MID])
        assertEquals(1, dist[ScoreBand.LOW])
        assertEquals(1, stats.highBandCount(lamps, WeightScheme.BALANCED))
        assertTrue(stats.viewsBandConsistent(lamps, WeightScheme.BALANCED))
        assertEquals(2.0, stats.averageRank(lamps, WeightScheme.BALANCED), 1e-9)
        assertTrue(stats.scoreSpread(lamps, WeightScheme.BALANCED) > 0.0)
        assertEquals(0, stats.topKOverlap(lamps, 1))
    }
}
