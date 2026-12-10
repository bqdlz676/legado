package io.legado.app.core.host.cordbundleweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CordBundleWeightHost 单元测试：降序名次、TopK 截断、两套权重切换、
 * 贡献分解、平分兜底、空榜与零字兜底、状态因子、统计归集。JUnit4。
 */
class CordBundleWeightHostTest {

    private val host = CordBundleWeightHost()
    private val stats = CordBundleWeightStats()

    private fun sample() = listOf(
        WeightItem("a", 100L, Preservation.INTACT),
        WeightItem("b", 50L, Preservation.DAMAGED),
        WeightItem("c", 10L, Preservation.LOST)
    )

    /** 总分降序：第一名总分最高。 */
    @Test
    fun rankDescendingByTotal() {
        val ranking = host.rank(sample(), 3, WeightScheme.CHAR_FIRST)
        assertEquals("a", ranking.scores.first().itemId)
        assertTrue(ranking.scores.first().total >= ranking.scores.last().total)
    }

    /** TopK 截断：取两件时榜单只剩两件，名次从一起。 */
    @Test
    fun topKTruncatesList() {
        val ranking = host.rank(sample(), 2, WeightScheme.CHAR_FIRST)
        assertEquals(2, ranking.scores.size)
        assertEquals(1, ranking.scores.first().rank)
        assertEquals(2, ranking.scores.last().rank)
    }

    /** 字数优先：长篇残损排过短篇完璧。 */
    @Test
    fun charFirstFavorsLongerItem() {
        val items = listOf(
            WeightItem("damaged-long", 50L, Preservation.DAMAGED),
            WeightItem("intact-short", 10L, Preservation.INTACT)
        )
        val ranking = host.rank(items, 2, WeightScheme.CHAR_FIRST)
        assertEquals("damaged-long", ranking.scores.first().itemId)
    }

    /** 完藏优先：短篇完璧反超长篇残损。 */
    @Test
    fun preserveFirstFavorsIntactItem() {
        val items = listOf(
            WeightItem("damaged-long", 50L, Preservation.DAMAGED),
            WeightItem("intact-short", 10L, Preservation.INTACT)
        )
        val ranking = host.rank(items, 2, WeightScheme.PRESERVE_FIRST)
        assertEquals("intact-short", ranking.scores.first().itemId)
    }

    /** 贡献分解：两段之和等于总分。 */
    @Test
    fun partsSumToTotal() {
        val ranking = host.rank(sample(), 3, WeightScheme.CHAR_FIRST)
        ranking.scores.forEach { score ->
            assertEquals(score.total, score.charPart + score.preservePart, 1.0E-4)
        }
    }

    /** 平分兜底：总分相同时按编号升序，结果稳定。 */
    @Test
    fun tieBreakByIdAscending() {
        val items = listOf(
            WeightItem("zeta", 50L, Preservation.INTACT),
            WeightItem("alpha", 50L, Preservation.INTACT)
        )
        val ranking = host.rank(items, 2, WeightScheme.CHAR_FIRST)
        assertEquals("alpha", ranking.scores.first().itemId)
    }

    /** 空清单：返回空榜，不崩。 */
    @Test
    fun emptyListGivesEmptyRanking() {
        val ranking = host.rank(emptyList(), 5, WeightScheme.CHAR_FIRST)
        assertTrue(ranking.scores.isEmpty())
    }

    /** 全零字数：归一基准为零，字数段记零，不除零。 */
    @Test
    fun allZeroCharsNoCrash() {
        val items = listOf(
            WeightItem("x", 0L, Preservation.DAMAGED),
            WeightItem("y", 0L, Preservation.INTACT)
        )
        val ranking = host.rank(items, 2, WeightScheme.CHAR_FIRST)
        assertEquals(2, ranking.scores.size)
        assertTrue(ranking.scores.all { it.charPart == 0.0 })
    }

    /** 负字数：按零计，不产生负贡献。 */
    @Test
    fun negativeCharsClampedToZero() {
        val item = WeightItem("neg", -20L, Preservation.INTACT)
        val score = host.scoreOne(item, 100L, WeightScheme.CHAR_FIRST)
        assertTrue(score.charPart >= 0.0)
    }

    /** 完璧保存因子满格。 */
    @Test
    fun intactFactorIsFull() {
        val item = WeightItem("i", 10L, Preservation.INTACT)
        val score = host.scoreOne(item, 100L, WeightScheme.CHAR_FIRST)
        assertEquals(0.3, score.preservePart, 1.0E-4)
    }

    /** 残损因子六折。 */
    @Test
    fun damagedFactorIsSixtyPercent() {
        val item = WeightItem("d", 10L, Preservation.DAMAGED)
        val score = host.scoreOne(item, 100L, WeightScheme.CHAR_FIRST)
        assertEquals(0.18, score.preservePart, 1.0E-4)
    }

    /** 散佚因子二折。 */
    @Test
    fun lostFactorIsTwentyPercent() {
        val item = WeightItem("l", 10L, Preservation.LOST)
        val score = host.scoreOne(item, 100L, WeightScheme.CHAR_FIRST)
        assertEquals(0.06, score.preservePart, 1.0E-4)
    }

    /** 幂等：同批重复排序名次一致。 */
    @Test
    fun rankIsDeterministic() {
        val first = host.rank(sample(), 3, WeightScheme.CHAR_FIRST)
        val second = host.rank(sample(), 3, WeightScheme.CHAR_FIRST)
        assertEquals(first.scores.map { it.itemId }, second.scores.map { it.itemId })
    }

    /** K 大于藏品数：全量入榜，不补空名。 */
    @Test
    fun kLargerThanSizeReturnsAll() {
        val ranking = host.rank(sample(), 100, WeightScheme.CHAR_FIRST)
        assertEquals(3, ranking.scores.size)
    }

    /** K 恰等于藏品数：边界不截断，榜单与全量条数一致。 */
    @Test
    fun kEqualToItemCountReturnsAll() {
        // 手算：3 条，k=3 不大于条数，take(3) 全量；rankedCount=3。
        val ranking = host.rank(sample(), 3, WeightScheme.CHAR_FIRST)
        assertEquals(3, ranking.scores.size)
        assertEquals(3, ranking.rankedCount)
    }

    /** 字数恰等于本批最大值：归一到满额 1.0，字数段取满字数权重。 */
    @Test
    fun charsEqualMaxNormalizesToFull() {
        // 手算：chars=100、maxChars=100，归一 100/100=1.0；
        // CHAR_FIRST 字数权重 0.7，charPart=0.7×1.0=0.7（四位取整无尾差）。
        val item = WeightItem("a", 100L, Preservation.INTACT)
        val score = host.scoreOne(item, 100L, WeightScheme.CHAR_FIRST)
        assertEquals(0.7, score.charPart, 1.0E-4)
    }

    /** K 非正：返回空榜。 */
    @Test
    fun nonPositiveKGivesEmpty() {
        val ranking = host.rank(sample(), 0, WeightScheme.CHAR_FIRST)
        assertTrue(ranking.scores.isEmpty())
    }

    /** 状态归集：完璧、残损、散佚各计其数。 */
    @Test
    fun statsCountPreservationStates() {
        val ranking = host.rank(sample(), 3, WeightScheme.CHAR_FIRST)
        val s = stats.summarize(sample(), ranking)
        assertEquals(3, s.itemCount)
        assertEquals(1, s.intactCount)
        assertEquals(1, s.damagedCount)
        assertEquals(1, s.lostCount)
    }

    /** 入榜均分：空榜记零。 */
    @Test
    fun averageTotalZeroWhenEmpty() {
        val empty = WeightRanking(WeightScheme.CHAR_FIRST, 0, emptyList())
        val s = stats.summarize(emptyList(), empty)
        assertEquals(0.0, s.averageTotal, 1.0E-9)
        assertEquals(0.0, s.maxTotal, 1.0E-9)
    }

    /** 分解核对：每件都通过两段相等总分。 */
    @Test
    fun decomposeCheckAllPass() {
        val ranking = host.rank(sample(), 3, WeightScheme.PRESERVE_FIRST)
        val check = stats.decomposeCheck(ranking)
        assertTrue(check.values.all { it })
    }
}
