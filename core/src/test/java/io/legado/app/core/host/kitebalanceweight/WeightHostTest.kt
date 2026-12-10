package io.legado.app.core.host.kitebalanceweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * kitebalanceweight 双权重排序单测。
 * 覆盖：两套方案切换、TopK、贡献分解、空态、零值除零保护、幂等、统计口径。
 */
class WeightHostTest {

    private val host = WeightHost()
    private val stats = WeightStatsHost()

    private fun records() = listOf(
        KiteRecord("a", 2.0, 4.0),
        KiteRecord("b", 1.0, 8.0),
        KiteRecord("c", 3.0, 2.0)
    )

    @Test
    fun `均衡方案排序结果非空且名次从一起`() {
        val r = host.rankAll(records(), WeightScheme.BALANCED)
        assertEquals(3, r.total)
        assertEquals(1, r.entries.first().rank)
        assertEquals(3, r.entries.last().rank)
    }

    @Test
    fun `面积优先方案下大面积条目靠前`() {
        val r = host.rankAll(records(), WeightScheme.AREA_FIRST)
        assertEquals("c", r.entries.first().record.id)
    }

    @Test
    fun `TopK 截取指定条数`() {
        val r = host.rank(records(), WeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
        assertEquals(r.entries.first().record.id, r.topK.first().record.id)
    }

    @Test
    fun `空批返回确定空结果不抛异常`() {
        val r = host.rankAll(emptyList(), WeightScheme.BALANCED)
        assertTrue(r.entries.isEmpty())
        assertEquals(0, r.total)
    }

    @Test
    fun `全零指标分解为零不除零`() {
        val r = host.rankAll(listOf(KiteRecord("x", 0.0, 0.0)), WeightScheme.BALANCED)
        val b = r.entries.first().breakdown
        assertEquals(0.0, b.score, 1e-12)
        assertEquals(0.0, b.areaShare, 1e-12)
        assertEquals(0.0, b.hourShare, 1e-12)
    }

    @Test
    fun `批内最大面积归一化为一`() {
        val r = host.rankAll(records(), WeightScheme.BALANCED)
        val maxEntry = r.entries.maxByOrNull { it.breakdown.areaNorm }!!
        assertEquals(1.0, maxEntry.breakdown.areaNorm, 1e-12)
    }

    @Test
    fun `有得分条目两段占比之和为一`() {
        val r = host.rankAll(records(), WeightScheme.AREA_FIRST)
        for (e in r.entries) {
            if (e.breakdown.score > 0.0) {
                assertEquals(1.0, e.breakdown.areaShare + e.breakdown.hourShare, 1e-12)
            }
        }
    }

    @Test
    fun `总分并列时按编号升序兜底结果确定`() {
        val tied = listOf(
            KiteRecord("b", 1.0, 1.0),
            KiteRecord("a", 1.0, 1.0)
        )
        val r = host.rankAll(tied, WeightScheme.BALANCED)
        assertEquals("a", r.entries.first().record.id)
    }

    @Test
    fun `同批重复排序结果一致即幂等`() {
        val first = host.rankAll(records(), WeightScheme.BALANCED)
        val second = host.rankAll(records(), WeightScheme.BALANCED)
        assertEquals(first.entries.map { it.record.id }, second.entries.map { it.record.id })
    }

    @Test
    fun `负指标清洗为零不进入打分`() {
        val r = host.rankAll(listOf(KiteRecord("x", -2.0, -3.0)), WeightScheme.BALANCED)
        assertEquals(0.0, r.entries.first().breakdown.score, 1e-12)
    }

    @Test
    fun `NaN 指标清洗为零`() {
        val r = host.rankAll(
            listOf(KiteRecord("x", Double.NaN, Double.NaN)),
            WeightScheme.BALANCED
        )
        assertEquals(0.0, r.entries.first().breakdown.areaNorm, 1e-12)
    }

    @Test
    fun `TopK 为零时前列为空全量仍在`() {
        val r = host.rank(records(), WeightScheme.BALANCED, 0)
        assertTrue(r.topK.isEmpty())
        assertEquals(3, r.entries.size)
    }

    @Test
    fun `TopK 超过批量时截到全量`() {
        val r = host.rank(records(), WeightScheme.BALANCED, 99)
        assertEquals(3, r.topK.size)
    }

    @Test
    fun `空批统计回零值`() {
        val s = stats.summarize(RankResult.empty(WeightScheme.BALANCED))
        assertEquals(0, s.total)
        assertEquals(0.0, s.meanScore, 1e-12)
        assertEquals("", s.topId)
    }

    @Test
    fun `统计榜首编号与均值`() {
        val r = host.rankAll(records(), WeightScheme.AREA_FIRST)
        val s = stats.summarize(r)
        assertEquals("c", s.topId)
        assertTrue(s.meanScore > 0.0)
        assertTrue(s.maxScore >= s.minScore)
    }

    @Test
    fun `每套方案权重和为一`() {
        for (scheme in host.schemes()) {
            assertEquals(1.0, host.weightSum(scheme), 1e-12)
        }
    }

    @Test
    fun `两套方案可切换且标签不同`() {
        assertEquals("均衡", WeightScheme.BALANCED.label)
        assertEquals("面积优先", WeightScheme.AREA_FIRST.label)
        assertTrue(WeightScheme.AREA_FIRST.areaWeight > WeightScheme.BALANCED.areaWeight)
    }

    @Test
    fun `平均两段占比互补`() {
        val r = host.rankAll(records(), WeightScheme.BALANCED)
        assertEquals(1.0, stats.meanAreaShare(r) + stats.meanHourShare(r), 1e-12)
    }

    @Test
    fun `得分极差等于最高减最低`() {
        val r = host.rankAll(records(), WeightScheme.BALANCED)
        assertEquals(stats.maxScore(r) - stats.minScore(r), stats.scoreSpread(r), 1e-12)
    }

    @Test
    fun `单条得分中位数等于自身`() {
        val single = listOf(KiteRecord("x", 2.0, 4.0))
        val r = host.rankAll(single, WeightScheme.BALANCED)
        assertEquals(r.entries.first().breakdown.score, stats.medianScore(r), 1e-12)
    }

    @Test
    fun `有得分条目数统计总分大于零者`() {
        val r = host.rankAll(records(), WeightScheme.BALANCED)
        assertEquals(3, stats.scoredCount(r))
    }

    @Test
    fun `末位编号取榜尾条目`() {
        val r = host.rankAll(records(), WeightScheme.BALANCED)
        assertEquals(r.entries.last().record.id, stats.bottomId(r))
    }

    @Test
    fun `重复编号判不唯一`() {
        val dup = listOf(KiteRecord("a", 1.0, 1.0), KiteRecord("a", 2.0, 2.0))
        assertTrue(!host.hasUniqueIds(dup))
    }

    @Test
    fun `单条自检得分等于两权重之和`() {
        val single = KiteRecord("x", 2.0, 4.0)
        assertEquals(1.0, host.selfScore(single, WeightScheme.BALANCED), 1e-12)
    }
}
