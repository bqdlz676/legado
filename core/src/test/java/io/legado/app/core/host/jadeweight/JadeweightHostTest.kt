package io.legado.app.core.host.jadeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * jadeweight 评级测试：覆盖正常排序、TopK、贡献分解、两套权重切换、空态与非法入参。
 * 断言口径：错误态榜单为空列表；并列条目按 id 升序稳定排列。
 */
class JadeweightHostTest {

    private val host = JadeweightHost()

    private fun sampleItems() = listOf(
        WeightItem("ding-a", 80, 0.9),
        WeightItem("ding-b", 20, 0.2)
    )

    @Test
    fun topEntryRanksFirst() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(WeightError.OK, result.error)
        assertEquals("ding-a", result.ranked.first().item.id)
    }

    @Test
    fun `TopK 截取指定数量`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 1)
        assertEquals(1, result.topK.size)
        assertEquals(2, result.ranked.size)
    }

    @Test
    fun contributionPartsSumToTotal() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        val entry = result.ranked.first()
        val contribution = entry.contribution
        assertEquals(
            contribution.charPart + contribution.densityPart,
            contribution.total,
            1e-9
        )
    }

    @Test
    fun balancedSharesSumToUnit() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        val contribution = result.ranked.first().contribution
        assertEquals(1.0, contribution.charShare + contribution.densityShare, 1e-9)
    }

    @Test
    fun inscriptionFirstCharShareRises() {
        val balanced = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        val inscribed = host.rank(sampleItems(), WeightScheme.INSCRIPTION_FIRST, 2)
        val balancedShare = balanced.ranked.first().contribution.charShare
        val inscribedShare = inscribed.ranked.first().contribution.charShare
        assertTrue(inscribedShare > balancedShare)
    }

    @Test
    fun repeatedRatingReproducible() {
        val first = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        val second = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(first.ranked.map { it.item.id }, second.ranked.map { it.item.id })
    }

    @Test
    fun emptyListReturnsEmptyError() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 2)
        assertEquals(WeightError.EMPTY_LIST, result.error)
        assertTrue(result.ranked.isEmpty())
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun zeroInputsYieldZeroScore() {
        val result = host.rank(
            listOf(WeightItem("bare", 0, 0.0)),
            WeightScheme.BALANCED,
            1
        )
        assertEquals(0.0, result.ranked.first().contribution.total, 1e-9)
    }

    @Test
    fun singleItemRanksFirst() {
        val result = host.rank(
            listOf(WeightItem("one", 30, 0.4)),
            WeightScheme.BALANCED,
            5
        )
        assertEquals(1, result.ranked.first().rank)
    }

    @Test
    fun negativeCharsFlaggedInvalid() {
        val result = host.rank(
            listOf(WeightItem("bad", -5, 0.4)),
            WeightScheme.BALANCED,
            1
        )
        assertEquals(WeightError.ILLEGAL_CHARS, result.error)
    }

    @Test
    fun densityAboveMaxFlaggedInvalid() {
        val result = host.rank(
            listOf(WeightItem("bad", 30, 1.5)),
            WeightScheme.BALANCED,
            1
        )
        assertEquals(WeightError.ILLEGAL_DENSITY, result.error)
    }

    @Test
    fun `密度为 NaN 归入非法密度错误码`() {
        val result = host.rank(
            listOf(WeightItem("bad", 30, Double.NaN)),
            WeightScheme.BALANCED,
            1
        )
        assertEquals(WeightError.ILLEGAL_DENSITY, result.error)
    }

    /** 密度恰为上限 1.0 合法收下：判定式 `> WEIGHT_DENSITY_MAX` 才判越界，上界闭区间。 */
    @Test
    fun densityAtMaxAccepted() {
        // 手算：密度 1.0 不大于上限；BALANCED 密度段 = 0.5 × 1.0 = 0.5，铭文 30 归一 0.3、铭文段 0.15。
        val result = host.rank(
            listOf(WeightItem("cap", 30, WEIGHT_DENSITY_MAX)),
            WeightScheme.BALANCED,
            1
        )
        assertEquals(WeightError.OK, result.error)
        assertEquals(0.5, result.ranked.first().contribution.densityPart, 1e-9)
    }

    /** 铭文数恰为基准字数：归一到满额 1.0，铭文段取方案铭文权重，不被钳到更低。 */
    @Test
    fun baselineCharsNormalizeToFull() {
        // 手算：chars=100=BASELINE，charNorm=100/100=1.0；BALANCED 铭文段 = 0.5 × 1.0 = 0.5。
        val result = host.rank(
            listOf(WeightItem("base", WEIGHT_CHARS_BASELINE, 0.5)),
            WeightScheme.BALANCED,
            1
        )
        assertEquals(WeightError.OK, result.error)
        assertEquals(0.5, result.ranked.first().contribution.charPart, 1e-9)
    }

    @Test
    fun hugeCharsCappedByBaseline() {
        val result = host.rank(
            listOf(WeightItem("huge", 500, 0.0)),
            WeightScheme.INSCRIPTION_FIRST,
            1
        )
        assertTrue(result.ranked.first().contribution.charPart <= 0.7 + 1e-9)
    }

    @Test
    fun zeroDensityNoNegativeScore() {
        val result = host.rank(
            listOf(WeightItem("thin", 10, 0.0)),
            WeightScheme.BALANCED,
            1
        )
        assertTrue(result.ranked.first().contribution.total >= 0.0)
    }

    @Test
    fun `并列时按 id 升序稳定兜底`() {
        val items = listOf(
            WeightItem("d", 50, 0.5),
            WeightItem("c", 50, 0.5)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("c", result.ranked.first().item.id)
        assertEquals("d", result.ranked.last().item.id)
    }

    @Test
    fun `TopK 大于条目数时返回全部`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        assertEquals(2, result.topK.size)
    }

    @Test
    fun `TopK 取零返回空榜并记错误码`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 0)
        assertEquals(WeightError.BAD_TOPK, result.error)
        assertTrue(result.topK.isEmpty())
    }

    // 手算：密度判定 `< WEIGHT_DENSITY_MIN(0.0)` 越界，-0.1 紧邻下界之外，归 ILLEGAL_DENSITY。
    @Test
    fun densityBelowMinFlaggedInvalid() {
        val result = host.rank(
            listOf(WeightItem("bad", 30, -0.1)),
            WeightScheme.BALANCED,
            1
        )
        assertEquals(WeightError.ILLEGAL_DENSITY, result.error)
    }

    // 手算：密度判定 `> WEIGHT_DENSITY_MAX(1.0)` 越界，1.0001 紧邻上界之外，归 ILLEGAL_DENSITY。
    @Test
    fun densityJustAboveMaxFlaggedInvalid() {
        val result = host.rank(
            listOf(WeightItem("bad", 30, 1.0001)),
            WeightScheme.BALANCED,
            1
        )
        assertEquals(WeightError.ILLEGAL_DENSITY, result.error)
    }

    @Test
    fun summaryAverageMatchesRanking() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        val stats = JadeweightStats().summarize(result)
        assertEquals(2, stats.itemCount)
        assertTrue(stats.avgScore > 0.0)
        assertTrue(stats.decomposed)
    }
}
