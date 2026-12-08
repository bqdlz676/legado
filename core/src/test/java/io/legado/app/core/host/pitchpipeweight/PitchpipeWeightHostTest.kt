package io.legado.app.core.host.pitchpipeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖两套方案排序、TopK 截断、贡献分解、退化归一化、并列次序与空态。
 */
class PitchpipeWeightHostTest {

    private val host = PitchpipeWeightHost()
    private val summarizer = PitchpipeWeightStatsSummarizer()

    private fun sampleItems() = listOf(
        PitchpipeWeightItem("A", 10, 100.0),
        PitchpipeWeightItem("B", 5, 300.0),
        PitchpipeWeightItem("C", 8, 200.0)
    )

    @Test
    fun `枚数优先方案枚数最高者居首`() {
        val ranked = host.rankAll(sampleItems(), PitchpipeWeightScheme.COUNT_FIRST)
        assertEquals("A", ranked.first().itemId)
        assertEquals(1, ranked.first().rank)
    }

    @Test
    fun `TopK 截断只保留前两条`() {
        val top = host.rankTopK(sampleItems(), PitchpipeWeightScheme.COUNT_FIRST, 2)
        assertEquals(2, top.size)
        assertEquals("A", top[0].itemId)
        assertEquals("C", top[1].itemId)
    }

    @Test
    fun `音域优先方案跨度最大者居首`() {
        val ranked = host.rankAll(sampleItems(), PitchpipeWeightScheme.SPAN_FIRST)
        assertEquals("B", ranked.first().itemId)
    }

    @Test
    fun `两套方案头部次序相反`() {
        val byCount = host.rankAll(sampleItems(), PitchpipeWeightScheme.COUNT_FIRST)
        val bySpan = host.rankAll(sampleItems(), PitchpipeWeightScheme.SPAN_FIRST)
        assertEquals("A", byCount.first().itemId)
        assertEquals("B", bySpan.first().itemId)
    }

    @Test
    fun `两项贡献之和等于总分`() {
        val ranked = host.rankAll(sampleItems(), PitchpipeWeightScheme.COUNT_FIRST)
        ranked.forEach {
            assertEquals(it.totalScore, it.countContribution + it.spanContribution, 1.0e-9)
        }
    }

    @Test
    fun `批次内两维全相等时归一化为零点五`() {
        val items = listOf(
            PitchpipeWeightItem("X", 6, 120.0),
            PitchpipeWeightItem("Y", 6, 120.0)
        )
        val ranked = host.rankAll(items, PitchpipeWeightScheme.COUNT_FIRST)
        ranked.forEach {
            assertEquals(0.5, it.normalizedCount, 1.0e-9)
            assertEquals(0.5, it.normalizedSpan, 1.0e-9)
        }
    }

    @Test
    fun `空批次打分返回空表不崩`() {
        assertTrue(host.rankAll(emptyList(), PitchpipeWeightScheme.COUNT_FIRST).isEmpty())
    }

    @Test
    fun `同批同方案两次排序结果一致即幂等`() {
        val first = host.rankAll(sampleItems(), PitchpipeWeightScheme.SPAN_FIRST)
        val second = host.rankAll(sampleItems(), PitchpipeWeightScheme.SPAN_FIRST)
        assertEquals(first, second)
    }

    @Test
    fun `TopK 为零返回空表`() {
        assertTrue(host.rankTopK(sampleItems(), PitchpipeWeightScheme.COUNT_FIRST, 0).isEmpty())
    }

    @Test
    fun `TopK 大于批次长度返回全量`() {
        val top = host.rankTopK(sampleItems(), PitchpipeWeightScheme.COUNT_FIRST, 99)
        assertEquals(3, top.size)
    }

    @Test
    fun `总分并列时按条目标识升序`() {
        val items = listOf(
            PitchpipeWeightItem("B", 6, 120.0),
            PitchpipeWeightItem("A", 6, 120.0)
        )
        val ranked = host.rankAll(items, PitchpipeWeightScheme.COUNT_FIRST)
        assertEquals("A", ranked.first().itemId)
    }

    @Test
    fun `负枚数与负跨度归一化仍出确定分数`() {
        val items = listOf(
            PitchpipeWeightItem("N", -3, -50.0),
            PitchpipeWeightItem("P", 4, 80.0)
        )
        val ranked = host.rankAll(items, PitchpipeWeightScheme.COUNT_FIRST)
        assertEquals(2, ranked.size)
        assertTrue(ranked.all { it.totalScore in 0.0..1.0 })
    }

    @Test
    fun `汇总批次均值与头部条目正确`() {
        val ranked = host.rankAll(sampleItems(), PitchpipeWeightScheme.COUNT_FIRST)
        val stats = summarizer.summarize(ranked)
        assertEquals(3, stats.total)
        assertEquals("A", stats.topItemId)
        assertTrue(stats.meanScore in 0.0..1.0)
    }

    @Test
    fun `空序列汇总全零`() {
        val stats = summarizer.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals("", stats.topItemId)
        assertEquals(0.0, stats.topScore, 1.0e-9)
    }

    @Test
    fun `名次反查找不到返回零`() {
        val ranked = host.rankAll(sampleItems(), PitchpipeWeightScheme.COUNT_FIRST)
        assertEquals(0, host.rankOf(ranked, "Z"))
        assertEquals(1, host.rankOf(ranked, "A"))
    }

    @Test
    fun `枚数侧贡献占比落在零一区间`() {
        val ranked = host.rankAll(sampleItems(), PitchpipeWeightScheme.COUNT_FIRST)
        val stats = summarizer.summarize(ranked)
        assertTrue(summarizer.countContributionRatio(stats) in 0.0..1.0)
    }

    @Test
    fun `scheme compare pairs helpers`() {
        val ranked = host.rankAll(sampleItems(), PitchpipeWeightScheme.COUNT_FIRST)
        val schemes = host.compareSchemes(sampleItems())
        assertEquals(2, schemes.size)
        assertTrue(schemes.containsKey(PitchpipeWeightScheme.COUNT_FIRST))
        assertTrue(schemes.containsKey(PitchpipeWeightScheme.SPAN_FIRST))

        val pairs = host.schemePairs(sampleItems())
        assertEquals(3, pairs.size)
        assertEquals(1, pairs.first { it.itemId == "A" }.countFirstRank)
        assertEquals("A", host.compareTwo(
            PitchpipeWeightItem("A", 10, 100.0),
            PitchpipeWeightItem("B", 5, 300.0),
            PitchpipeWeightScheme.COUNT_FIRST))
        assertTrue(host.holdsRank(ranked, 1, "A"))
        assertTrue(host.holdsRank(ranked, 2, "C"))
        assertTrue(host.schemeDescription(PitchpipeWeightScheme.COUNT_FIRST).contains("枚数优先"))
    }

    @Test
    fun `math tie and breakdown`() {
        assertEquals(1.0, PitchpipeWeightMath.weightSum(PitchpipeWeightScheme.COUNT_FIRST), 1e-9)
        assertTrue(PitchpipeWeightMath.isDegenerate(6.0, 6.0))
        assertFalse(PitchpipeWeightMath.isDegenerate(5.0, 8.0))
        assertEquals(0.7, PitchpipeWeightMath.countSideRatio(0.7, 0.3), 1e-9)
        assertEquals(0.0, PitchpipeWeightMath.countSideRatio(0.0, 0.0), 1e-9)

        val tied = listOf(
            PitchpipeWeightItem("B", 6, 120.0),
            PitchpipeWeightItem("A", 6, 120.0)
        )
        val ranked = host.rankAll(tied, PitchpipeWeightScheme.COUNT_FIRST)
        assertEquals(listOf("A", "B"), host.tieGroupIds(ranked, ranked.first().totalScore))
        assertTrue(host.breakdownText(ranked.first()).contains("总分"))
        assertEquals(PitchpipeWeightScheme.COUNT_FIRST, PitchpipeWeightScheme.safeOf("nope"))
    }
}
