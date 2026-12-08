package io.legado.app.core.host.rubbingweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：总分与贡献分解、TopK、降序稳定、两套方案切换、
 * 同年份中性、空榜与越界入参、幂等与交集。
 */
class RubbingWeightHostTest {

    private val host = RubbingWeightHost()
    private val aggregator = RubbingWeightStatsAggregator()

    private val entries = listOf(
        RubbingWeightEntry("a", "甲", 0.9, 200),
        RubbingWeightEntry("b", "乙", 0.6, 800),
        RubbingWeightEntry("c", "丙", 0.3, 1200)
    )

    @Test
    fun `总分等于可读性贡献加年代贡献`() {
        val ranked = host.scoreBatch(entries, RubbingScheme.READABILITY_FIRST.key)
        val item = ranked.first { it.id == "b" }
        assertEquals(item.legPart + item.eraPart, item.totalScore, 1e-9)
    }

    @Test
    fun `贡献分解均非负`() {
        val ranked = host.scoreBatch(entries, RubbingScheme.ERA_FIRST.key)
        ranked.forEach {
            assertTrue(it.legPart >= 0.0)
            assertTrue(it.eraPart >= 0.0)
        }
    }

    @Test
    fun `TopK 返回指定条数`() {
        val top = host.rank(entries, RubbingScheme.READABILITY_FIRST.key, 2)
        assertEquals(2, top.size)
    }

    @Test
    fun `榜单按总分降序`() {
        val ranked = host.scoreBatch(entries, RubbingScheme.READABILITY_FIRST.key)
        for (i in 1 until ranked.size) {
            assertTrue(ranked[i - 1].totalScore >= ranked[i].totalScore)
        }
    }

    @Test
    fun `可读性方案榜首为高可读条目`() {
        val top = host.rank(entries, RubbingScheme.READABILITY_FIRST.key, 1)
        assertEquals("a", top.first().id)
    }

    @Test
    fun `年代方案榜首为最古条目`() {
        val top = host.rank(entries, RubbingScheme.ERA_FIRST.key, 1)
        // 年代分 (maxYear-year)/span：year 越小越古分越高，a=200 最古得 1.0，榜首为 a。
        assertEquals("a", top.first().id)
    }

    @Test
    fun `两套方案可切换且取向标注不同`() {
        val read = host.schemeOf(RubbingScheme.READABILITY_FIRST.key)
        val era = host.schemeOf(RubbingScheme.ERA_FIRST.key)
        assertEquals("可读性取向", read.orientation)
        assertEquals("年代取向", era.orientation)
    }

    @Test
    fun `同年份批次年代分取中性零点五`() {
        val sameYear = listOf(
            RubbingWeightEntry("x", "戊", 0.5, 900),
            RubbingWeightEntry("y", "己", 0.4, 900)
        )
        val scores = host.eraScores(sameYear)
        assertEquals(0.5, scores["x"]!!, 1e-9)
        assertEquals(0.5, scores["y"]!!, 1e-9)
    }

    @Test
    fun `空列表返回空榜不崩`() {
        assertTrue(host.rank(emptyList(), RubbingScheme.ERA_FIRST.key, 3).isEmpty())
    }

    @Test
    fun `K 大于条目数返回全部`() {
        val top = host.rank(entries, RubbingScheme.ERA_FIRST.key, 10)
        assertEquals(entries.size, top.size)
    }

    @Test
    fun `K 为零返回空榜`() {
        assertTrue(host.rank(entries, RubbingScheme.ERA_FIRST.key, 0).isEmpty())
    }

    @Test
    fun `可读率为 NaN 按零可读兜底不崩`() {
        val bad = listOf(RubbingWeightEntry("z", "残", Double.NaN, 500))
        val ranked = host.scoreBatch(bad, RubbingScheme.READABILITY_FIRST.key)
        assertEquals(0.0, ranked.first().legPart, 1e-9)
    }

    @Test
    fun `公元前年份参与归一不崩`() {
        val bc = listOf(
            RubbingWeightEntry("p", "秦", 0.7, -200),
            RubbingWeightEntry("q", "汉", 0.5, 200)
        )
        val ranked = host.scoreBatch(bc, RubbingScheme.ERA_FIRST.key)
        assertEquals(2, ranked.size)
    }

    @Test
    fun `同一批次两次排序一致幂等`() {
        assertEquals(
            host.rank(entries, RubbingScheme.ERA_FIRST.key, 3),
            host.rank(entries, RubbingScheme.ERA_FIRST.key, 3)
        )
    }

    @Test
    fun `两套方案 TopK 交集取共同条目`() {
        val common = host.intersectionTopK(entries, 2)
        // 可读优先 Top2 [a,b]；年代优先 a(0.97)、b(0.46) 亦 Top2 [a,b]，交集按可读名次 [a,b]。
        assertEquals(listOf("a", "b"), common)
    }

    @Test
    fun `同分按编号升序兜底次序稳定`() {
        val same = listOf(
            RubbingWeightEntry("y", "乙", 0.5, 500),
            RubbingWeightEntry("x", "甲", 0.5, 500)
        )
        val ranked = host.scoreBatch(same, RubbingScheme.READABILITY_FIRST.key)
        assertEquals("x", ranked.first().id)
    }

    @Test
    fun `空榜统计返回零值`() {
        val stats = aggregator.summarize(emptyList(), RubbingScheme.ERA_FIRST)
        assertEquals(0, stats.count)
        assertEquals(0.0, stats.scoreMedian, 1e-9)
    }
}
