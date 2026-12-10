package io.legado.app.core.host.drillheadweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序 Host 测试（JUnit4）。
 * 覆盖正常排序、两套方案切换、TopK 截取、贡献分解、空态、NaN/零工时兜底与幂等。
 */
class DrillheadweightHostTest {

    private val host = DrillheadweightHost()
    private val stats = DrillheadweightStats()
    private val delta = 1e-9

    private fun sample() = listOf(
        DrillheadweightItem("A", 0.80, 4.0),
        DrillheadweightItem("B", 0.50, 2.0),
        DrillheadweightItem("C", 0.60, 6.0)
    )

    @Test
    fun `单件排序成功并写入名次`() {
        val r = host.rank(listOf(DrillheadweightItem("X", 0.7, 3.0)), WeightScheme.BALANCED, 3)
        assertEquals(1, r.total)
        assertEquals("X", r.all.first().pieceId)
        assertEquals(1, r.all.first().rank)
    }

    @Test
    fun `高成器低工时件排在最前`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals("A", r.all.first().pieceId)
        assertEquals("C", r.all.last().pieceId)
    }

    @Test
    fun `工时段反向归一工时低者得分高`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        val b = r.all.first { it.pieceId == "B" }
        assertTrue(b.normHourTerm > 0.99)
    }

    @Test
    fun `均衡方案两段权重各半`() {
        assertEquals(0.5, WeightScheme.BALANCED.yieldWeight, delta)
        assertEquals(0.5, WeightScheme.BALANCED.hourWeight, delta)
    }

    @Test
    fun `成器优先方案成器权重高于工时权重`() {
        assertTrue(WeightScheme.YIELD_FIRST.yieldWeight > WeightScheme.YIELD_FIRST.hourWeight)
    }

    @Test
    fun `单件两段贡献占比之和为一`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        r.all.forEach {
            assertEquals(1.0, it.yieldShare + it.hourShare, delta)
        }
    }

    @Test
    fun `TopK 截取指定件数`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
        assertEquals(3, r.total)
    }

    @Test
    fun `TopK 超过件数取全量`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 10)
        assertEquals(3, r.topK.size)
    }

    @Test
    fun `TopK 非正取空列表`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 0)
        assertTrue(r.topK.isEmpty())
    }

    @Test
    fun `空列表返回空排序不抛异常`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertEquals(0, r.total)
        assertTrue(r.all.isEmpty())
        assertTrue(r.topK.isEmpty())
    }

    @Test
    fun `成器率 NaN 兜底为零不污染排序`() {
        val items = listOf(
            DrillheadweightItem("Z", Double.NaN, 3.0),
            DrillheadweightItem("Y", 0.6, 3.0)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(2, r.total)
        assertEquals("Y", r.all.first().pieceId)
    }

    @Test
    fun `零工时兜底为最差时段不除零`() {
        val items = listOf(
            DrillheadweightItem("Z", 0.6, 0.0),
            DrillheadweightItem("Y", 0.6, 3.0)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("Y", r.all.first().pieceId)
    }

    @Test
    fun `并列分按件号升序破并列`() {
        val items = listOf(
            DrillheadweightItem("P2", 0.5, 5.0),
            DrillheadweightItem("P1", 0.5, 5.0)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("P1", r.all.first().pieceId)
        assertEquals("P2", r.all.last().pieceId)
    }

    @Test
    fun `两次排序结果幂等`() {
        val a = host.rank(sample(), WeightScheme.YIELD_FIRST, 3)
        val b = host.rank(sample(), WeightScheme.YIELD_FIRST, 3)
        assertEquals(a.all.map { it.pieceId }, b.all.map { it.pieceId })
    }

    @Test
    fun `空排序汇总返回全零`() {
        val empty = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        val s = stats.summarize(empty)
        assertEquals(0, s.total)
        assertEquals("", s.bestPieceId)
        assertEquals(0.0, s.avgScore, delta)
    }

    @Test
    fun `汇总最优件为排名第一`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        val s = stats.summarize(r)
        assertEquals("A", s.bestPieceId)
        assertEquals(r.all.first().score, s.bestScore, delta)
    }

    @Test
    fun `两套方案均分差可计算`() {
        val balanced = host.rank(sample(), WeightScheme.BALANCED, 3)
        val yieldFirst = host.rank(sample(), WeightScheme.YIELD_FIRST, 3)
        val gap = stats.scoreGap(yieldFirst, balanced)
        assertTrue(!gap.isNaN())
    }

    @Test
    fun `归一化区间极值与零极差记满分`() {
        val b = host.bounds(sample())
        assertEquals(0.5, b.minYield, delta)
        assertEquals(0.8, b.maxYield, delta)
        assertEquals(2.0, b.minHours, delta)
        assertEquals(6.0, b.maxHours, delta)
        val flat = host.bounds(listOf(DrillheadweightItem("X", 0.6, 3.0)))
        assertEquals(1.0, host.normalizeYield(0.6, flat), delta)
        assertEquals(1.0, host.normalizeHour(3.0, flat), delta)
    }

    @Test
    fun `名次回查与单看成器排序`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals(1, stats.rankOf(r, "A"))
        assertEquals(0, stats.rankOf(r, "missing"))
        assertEquals("A", host.rankByYield(sample()).first().pieceId)
    }

    @Test
    fun `末位得分前两件号与两段合计`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals(0.166667, stats.worstScore(r), 1e-6)
        assertEquals(listOf("A", "B"), stats.topPieceIds(r, 2))
        val (yt, ht) = stats.segmentTotals(r)
        assertTrue(yt + ht > 0.0)
    }
}
