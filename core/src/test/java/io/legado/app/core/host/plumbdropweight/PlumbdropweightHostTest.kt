package io.legado.app.core.host.plumbdropweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖两套方案排序方向、TopK 截断、贡献分解、非法条目隔离与空态。
 */
class PlumbdropweightHostTest {

    private val host = PlumbdropweightHost()
    private val stats = PlumbdropweightStats()

    private fun sampleItems(): List<PlumbdropweightItem> {
        return listOf(
            PlumbdropweightItem("A", 10.0, 2.0),
            PlumbdropweightItem("B", 8.0, 1.0),
            PlumbdropweightItem("C", 5.0, 3.0)
        )
    }

    @Test
    fun balancedSchemeInkSaverRanksFirst() {
        val ranking = host.rank(sampleItems(), PlumbdropweightScheme.BALANCED, 3)
        assertEquals("B", ranking.top.first().id)
        assertEquals(3, ranking.total)
    }

    @Test
    fun linePriorityLongEntryRanksFirst() {
        val ranking = host.rank(sampleItems(), PlumbdropweightScheme.LINE_PRIORITY, 3)
        assertEquals("A", ranking.top.first().id)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val ranking = host.rank(sampleItems(), PlumbdropweightScheme.BALANCED, 2)
        assertEquals(2, ranking.top.size)
    }

    @Test
    fun `TopK 大于参评条数时返回全部`() {
        val ranking = host.rank(sampleItems(), PlumbdropweightScheme.BALANCED, 10)
        assertEquals(3, ranking.top.size)
    }

    @Test
    fun contributionSharesSumToUnit() {
        val ranking = host.rank(sampleItems(), PlumbdropweightScheme.BALANCED, 3)
        for (scored in ranking.top) {
            val sum = scored.lineShare + scored.inkShare
            assertTrue(kotlin.math.abs(sum - 1.0) <= 1e-9)
        }
        assertEquals(1.0, stats.closureRatio(ranking), 1e-9)
    }

    @Test
    fun `空批次返回空 TopK 且不抛异常`() {
        val ranking = host.rank(emptyList(), PlumbdropweightScheme.BALANCED, 5)
        assertTrue(ranking.top.isEmpty())
        assertTrue(ranking.invalidIds.isEmpty())
        val batch = stats.summarize(ranking)
        assertEquals(0.0, batch.averageScore, 1e-9)
        assertEquals(0.0, batch.totalLineShare, 1e-9)
    }

    @Test
    fun `NaN 条目标记为非法且不进排序`() {
        val items = listOf(
            PlumbdropweightItem("X", Double.NaN, 2.0),
            PlumbdropweightItem("Y", 8.0, 1.0)
        )
        val ranking = host.rank(items, PlumbdropweightScheme.BALANCED, 5)
        assertEquals(listOf("X"), ranking.invalidIds)
        assertEquals("Y", ranking.top.first().id)
    }

    @Test
    fun negativeInkItemMarkedInvalid() {
        val items = listOf(PlumbdropweightItem("Z", 8.0, -1.0))
        val ranking = host.rank(items, PlumbdropweightScheme.BALANCED, 5)
        assertEquals(listOf("Z"), ranking.invalidIds)
        assertTrue(ranking.top.isEmpty())
    }

    @Test
    fun blankIdItemMarkedInvalid() {
        val items = listOf(PlumbdropweightItem("  ", 8.0, 1.0))
        val ranking = host.rank(items, PlumbdropweightScheme.BALANCED, 5)
        assertTrue(ranking.invalidIds.first().isNotBlank())
    }

    @Test
    fun `全部线长为零时得分落零不产生 NaN`() {
        val items = listOf(
            PlumbdropweightItem("P", 0.0, 1.0),
            PlumbdropweightItem("Q", 0.0, 2.0)
        )
        val ranking = host.rank(items, PlumbdropweightScheme.BALANCED, 5)
        for (scored in ranking.top) {
            assertTrue(scored.score >= 0.0)
            assertTrue(scored.score.isFinite())
        }
    }

    @Test
    fun schemeRankOrderCanFlip() {
        val balanced = host.rank(sampleItems(), PlumbdropweightScheme.BALANCED, 3)
        val lineFirst = host.rank(sampleItems(), PlumbdropweightScheme.LINE_PRIORITY, 3)
        assertEquals("B", balanced.top.first().id)
        assertEquals("A", lineFirst.top.first().id)
    }

    @Test
    fun tieBrokenByIdAscending() {
        val items = listOf(
            PlumbdropweightItem("B", 6.0, 2.0),
            PlumbdropweightItem("A", 6.0, 2.0)
        )
        val ranking = host.rank(items, PlumbdropweightScheme.BALANCED, 2)
        assertEquals("A", ranking.top[0].id)
        assertEquals("B", ranking.top[1].id)
    }

    @Test
    fun repeatRankingStable() {
        val first = host.rank(sampleItems(), PlumbdropweightScheme.BALANCED, 3)
        val second = host.rank(sampleItems(), PlumbdropweightScheme.BALANCED, 3)
        assertEquals(first.top.map { it.id }, second.top.map { it.id })
        assertEquals(first.top.first().score, second.top.first().score, 1e-9)
    }

    @Test
    fun `汇总平均分按 TopK 条数计算`() {
        val ranking = host.rank(sampleItems(), PlumbdropweightScheme.BALANCED, 2)
        val batch = stats.summarize(ranking)
        assertEquals(2, batch.topCount)
        assertTrue(batch.averageScore > 0.0)
        assertEquals(0, batch.invalidCount)
    }

    @Test
    fun invalidItemsCountedInSummary() {
        val items = listOf(
            PlumbdropweightItem("M", 4.0, 1.0),
            PlumbdropweightItem("N", Double.NaN, 1.0)
        )
        val ranking = host.rank(items, PlumbdropweightScheme.BALANCED, 5)
        val batch = stats.summarize(ranking)
        assertEquals(1, batch.invalidCount)
    }

    @Test
    fun lineDominatedEntryRecognized() {
        val ranking = host.rank(sampleItems(), PlumbdropweightScheme.LINE_PRIORITY, 3)
        val batch = stats.summarize(ranking)
        assertTrue(stats.lineDominatedCount(batch, ranking) >= 1)
    }

    @Test
    fun schemeAverageGapFinite() {
        val balanced = host.rank(sampleItems(), PlumbdropweightScheme.BALANCED, 3)
        val lineFirst = host.rank(sampleItems(), PlumbdropweightScheme.LINE_PRIORITY, 3)
        val gap = stats.schemeGap(balanced, lineFirst)
        assertTrue(gap.isFinite())
    }
}
