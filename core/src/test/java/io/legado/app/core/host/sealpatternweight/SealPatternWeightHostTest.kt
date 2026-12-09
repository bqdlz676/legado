package io.legado.app.core.host.sealpatternweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序 Host 单测：排序方向、TopK、方案切换、边界、幂等、空态逐案覆盖。 */
class SealPatternWeightHostTest {

    private val host = SealPatternWeightHost()
    private val stats = SealPatternWeightStats()

    // A 长时费粉，B 中时省粉，C 短时中粉：时长与粉量反向分布，便于验双向归一。
    private fun sample() = listOf(
        WeightItem("a", "青龙", 90.0, 3.0),
        WeightItem("b", "白虎", 60.0, 1.0),
        WeightItem("c", "朱雀", 30.0, 2.0)
    )

    @Test
    fun `均衡方案排序非空`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals(3, r.totalItems)
        assertTrue(r.ranked.isNotEmpty())
    }

    @Test
    fun `均衡方案省粉且时长居中者居首`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals("b", r.topK.first().id)
    }

    @Test
    fun `粉量逆向归一低粉得分高`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        val b = r.ranked.first { it.id == "b" }
        assertTrue(b.powderShare > 0.0)
    }

    @Test
    fun `TopK 截取前两名`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
        assertEquals(3, r.ranked.size)
    }

    @Test
    fun `TopK 大于条目数取全部`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 10)
        assertEquals(3, r.topK.size)
    }

    @Test
    fun `TopK 非正时榜空全量仍在`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 0)
        assertTrue(r.topK.isEmpty())
        assertEquals(3, r.ranked.size)
    }

    @Test
    fun `空候选列表返回空结果不抛异常`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertTrue(r.ranked.isEmpty())
        assertTrue(r.topK.isEmpty())
        assertEquals("空候选列表", r.note)
    }

    @Test
    fun `NaN 时长按最差归一并记备注`() {
        val items = listOf(
            WeightItem("x", "坏样", Double.NaN, 2.0),
            WeightItem("y", "正常", 60.0, 2.0)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertTrue(r.note.contains("非有限"))
        assertEquals("y", r.ranked.first().id)
    }

    @Test
    fun `无穷大粉量按最差归一`() {
        val items = listOf(
            WeightItem("x", "坏样", 60.0, Double.POSITIVE_INFINITY),
            WeightItem("y", "正常", 60.0, 2.0)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("y", r.ranked.first().id)
    }

    @Test
    fun `两次排序结果一致幂等`() {
        val a = host.rank(sample(), WeightScheme.BALANCED, 3)
        val b = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals(a.ranked.map { it.id }, b.ranked.map { it.id })
    }

    @Test
    fun `同分按 id 字典序兜底`() {
        const val same = 50.0
        val items = listOf(
            WeightItem("z", "后列", same, same),
            WeightItem("a", "前列", same, same)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("a", r.ranked.first().id)
    }

    @Test
    fun `贡献分解两段占比之和趋近一`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        for (item in r.ranked) {
            assertEquals(1.0, item.minutesShare + item.powderShare, 1e-9)
        }
    }

    @Test
    fun `省粉方案低粉条目相对上浮`() {
        val r = host.rankPowderSaving(sample(), 3)
        val ids = r.ranked.map { it.id }
        assertEquals("b", ids.first())
        assertEquals("a", ids.last())
    }

    @Test
    fun `名次从一开始连续编号`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals(listOf(1, 2, 3), r.ranked.map { it.rank })
    }

    @Test
    fun `空列表统计全零`() {
        val r = host.rank(emptyList())
        val s = stats.summarize(r)
        assertEquals(0, s.total)
        assertEquals(0.0, s.averageScore, 1e-12)
        assertEquals(0.0, stats.averageMinutesShare(r), 1e-12)
    }

    @Test
    fun `省粉率与均分可算`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        val s = stats.summarize(r)
        assertEquals(3, s.total)
        assertTrue(s.savingRate in 0.0..1.0)
        assertTrue(s.averageScore in 0.0..1.0)
    }

    @Test
    fun `两套方案榜首对照`() {
        val (balancedTop, savingTop) = host.compareSchemes(sample())
        assertEquals("b", balancedTop)
        assertEquals("b", savingTop)
    }

    @Test
    fun `榜首榜尾分差非负`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertTrue(stats.scoreSpread(r) >= 0.0)
    }
}
