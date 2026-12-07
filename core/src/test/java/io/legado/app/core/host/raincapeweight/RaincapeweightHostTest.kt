package io.legado.app.core.host.raincapeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序单测：两套方案切换、TopK 截断、贡献分解、空榜兜底、
 * 非法条目剔除、并列确定性与幂等。
 */
class RaincapeweightHostTest {

    private val host = RaincapeweightHost()
    private val stats = RaincapeweightStats()

    private val sample = listOf(
        WeightItem("A", 100.0, 5.0),
        WeightItem("B", 200.0, 10.0),
        WeightItem("C", 150.0, 4.0)
    )

    @Test
    fun `均衡方案出榜且全量有序`() {
        val r = host.rank(sample, WeightScheme.BALANCED, 2)
        assertTrue(r.all.isNotEmpty())
        for (i in 1 until r.all.size) {
            assertTrue(r.all[i - 1].total >= r.all[i].total)
        }
    }

    @Test
    fun `面积优先方案首名为大面积笠品`() {
        val r = host.rank(sample, WeightScheme.AREA_FIRST, 1)
        assertEquals("B", r.topK.first().id)
    }

    @Test
    fun `TopK截断到指定人数`() {
        val r = host.rank(sample, WeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
        assertEquals(3, r.all.size)
    }

    @Test
    fun `每条贡献两项占比之和为一`() {
        val r = host.rank(sample, WeightScheme.BALANCED, 3)
        for (s in r.all) {
            assertEquals(1.0, s.areaShare + s.timeShare, 1e-9)
        }
    }

    @Test
    fun `同一样本两次排序幂等`() {
        val a = host.rank(sample, WeightScheme.BALANCED, 3)
        val b = host.rank(sample, WeightScheme.AREA_FIRST, 3)
        assertEquals(a.all.map { it.id }, host.rank(sample, WeightScheme.BALANCED, 3).all.map { it.id })
        assertTrue(b.all.isNotEmpty())
    }

    @Test
    fun `两套方案对照榜均可取`() {
        val both = host.rankBoth(sample, 2)
        assertEquals(2, both.size)
        assertTrue(both[WeightScheme.BALANCED]?.topK?.size == 2)
        assertTrue(both[WeightScheme.AREA_FIRST]?.topK?.size == 2)
    }

    @Test
    fun `空列表返回空榜不抛异常`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(r.topK.isEmpty())
        assertTrue(r.all.isEmpty())
        assertEquals(0, r.invalidCount)
    }

    @Test
    fun `单样本归一化取中性不除零`() {
        val r = host.rank(listOf(WeightItem("X", 80.0, 6.0)), WeightScheme.BALANCED, 1)
        val s = r.all.first()
        assertEquals(0.5, s.areaScore, 1e-9)
        assertEquals(0.5, s.timeScore, 1e-9)
    }

    @Test
    fun `全等样本归一化取中性`() {
        val same = listOf(WeightItem("P", 90.0, 6.0), WeightItem("Q", 90.0, 6.0))
        val r = host.rank(same, WeightScheme.BALANCED, 2)
        for (s in r.all) {
            assertEquals(0.5, s.areaScore, 1e-9)
            assertEquals(0.5, s.timeScore, 1e-9)
        }
    }

    @Test
    fun `负面积条目被剔除并计数`() {
        val items = sample + WeightItem("D", -10.0, 3.0)
        val r = host.rank(items, WeightScheme.BALANCED, 5)
        assertEquals(1, r.invalidCount)
        assertEquals(3, r.all.size)
    }

    @Test
    fun `NaN工时条目被剔除`() {
        val items = sample + WeightItem("E", 120.0, Double.NaN)
        val r = host.rank(items, WeightScheme.BALANCED, 5)
        assertEquals(1, r.invalidCount)
    }

    @Test
    fun `并列总分按id字典序确定性破并列`() {
        val tied = listOf(WeightItem("Z", 100.0, 5.0), WeightItem("A", 100.0, 5.0))
        val r = host.rank(tied, WeightScheme.BALANCED, 2)
        assertEquals("A", r.all[0].id)
        assertEquals("Z", r.all[1].id)
    }

    @Test
    fun `空榜汇总全零兜底`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        val s = stats.summarize(r)
        assertEquals(0, s.scoredCount)
        assertEquals(0.0, s.averageTotal, 1e-12)
        assertEquals(0.0, stats.topScore(r), 1e-12)
    }

    @Test
    fun `汇总总分均值与极差正确`() {
        val r = host.rank(sample, WeightScheme.BALANCED, 3)
        val s = stats.summarize(r)
        assertEquals(3, s.scoredCount)
        assertTrue(s.spread >= 0.0)
        assertTrue(s.maxTotal >= s.averageTotal)
    }

    @Test
    fun `k小于一按一名处理`() {
        val r = host.rank(sample, WeightScheme.BALANCED, 0)
        assertEquals(1, r.topK.size)
    }

    @Test
    fun `方案名未知时退回均衡`() {
        val scheme = WeightScheme.byName("不存在的方案")
        assertEquals(WeightScheme.BALANCED, scheme)
    }
}
