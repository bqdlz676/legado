package io.legado.app.core.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 月度回顾编排单测：取段数量与顺序、每段文案键、展示档、兜底键、环比方向、
 * 月份非法 / 未来月 / 全缺失 / 全零 / 新用户 / 极端值边界。纯 JVM；单测只写不跑，
 * 编译留待云端 CI。
 */
class MonthlyReviewComposerTest {

    private fun stats(
        minutes: Long? = null,
        finished: Int? = null,
        reading: Int? = null,
        streak: Int? = null,
        quotes: Int? = null,
        bookmarks: Int? = null,
        night: Double? = null,
        covered: Int? = null,
    ) = MonthlyStats(
        minutesRead = minutes, booksFinished = finished, booksReading = reading,
        longestStreakDays = streak, quoteCount = quotes, bookmarkCount = bookmarks,
        nightShare = night, booksCovered = covered,
    )

    private fun compose(
        current: MonthlyStats,
        previous: MonthlyStats? = null,
        isNewUser: Boolean = false,
        month: String = "2026-11",
        reference: String? = null,
    ) = MonthlyReviewComposer.compose(month, current, previous, isNewUser, reference)

    private fun List<ReviewSection>.on(d: ReviewDimension) = first { it.dimension == d }

    private fun asPartial(r: MonthlyReviewResult) = r.verdict as ReviewVerdict.PartialMissing

    @Test
    fun `正常满编八段全部上屏且结论正常`() {
        val current = stats(
            minutes = 75, finished = 3, reading = 2, streak = 5,
            quotes = 12, bookmarks = 9, night = 0.45, covered = 6,
        )
        val result = compose(current)

        assertEquals(true, result.verdict is ReviewVerdict.Normal)
        assertEquals(8, result.sections.size)
        assertEquals(8, result.sectionCount)
        assertEquals(false, result.isOnboardingDegraded)
        assertEquals(MonthlyReviewComposer.CARD_TITLE_KEY, result.cardTextKey)
    }

    @Test
    fun `主档封顶三段且按权重序排列`() {
        val current = stats(
            minutes = 75, finished = 3, reading = 2, streak = 5,
            quotes = 12, bookmarks = 9, night = 0.45, covered = 6,
        )
        val result = compose(current)
        val primary = result.sections.filter { it.tier == ReviewTier.PRIMARY }
        val secondary = result.sections.filter { it.tier == ReviewTier.SECONDARY }

        assertEquals(3, primary.size)
        assertEquals(
            listOf(ReviewDimension.MINUTES, ReviewDimension.FINISHED, ReviewDimension.STREAK),
            primary.map { it.dimension },
        )
        assertEquals(
            listOf(ReviewDimension.COVERED, ReviewDimension.READING, ReviewDimension.QUOTES,
                ReviewDimension.BOOKMARKS, ReviewDimension.NIGHT),
            secondary.map { it.dimension },
        )
    }

    @Test
    fun `阅读分钟两位小数满百小时整数阈值边界`() {
        val below = compose(stats(minutes = 75)).sections.on(ReviewDimension.MINUTES)
        assertEquals("1.25", below.formattedValue)
        assertEquals("小时", below.unit)
        assertEquals(ReviewTier.PRIMARY, below.tier)

        val hundred = compose(stats(minutes = 6000)).sections.on(ReviewDimension.MINUTES)
        assertEquals("100.00", hundred.formattedValue)

        val over = compose(stats(minutes = 6300)).sections.on(ReviewDimension.MINUTES)
        assertEquals("105", over.formattedValue)
    }

    @Test
    fun `仅一分钟与零分钟都落隐藏兜底不渲染裸零`() {
        val one = compose(stats(minutes = 1)).sections.on(ReviewDimension.MINUTES)
        assertEquals(ReviewTier.HIDDEN, one.tier)
        assertEquals(true, one.needsFallback)
        assertEquals("review.fallback.minutes", one.textKey)
        assertEquals("", one.formattedValue)
        assertNotNull(one.numericValue)

        val zero = compose(stats(minutes = 0)).sections.on(ReviewDimension.MINUTES)
        assertEquals(ReviewTier.HIDDEN, zero.tier)
        assertEquals(true, zero.needsFallback)
        assertEquals("", zero.formattedValue)
    }

    @Test
    fun `时长维度缺失走兜底键且环比无对比`() {
        val result = compose(stats(finished = 3), previous = stats(minutes = 100))
        val section = result.sections.on(ReviewDimension.MINUTES)

        assertEquals(ReviewTier.HIDDEN, section.tier)
        assertEquals(true, section.needsFallback)
        assertEquals(ReviewDirection.NO_COMPARISON, section.comparison)
        assertEquals(null, section.numericValue)
    }

    @Test
    fun `读完零本落兜底键`() {
        val section = compose(stats(finished = 0)).sections.on(ReviewDimension.FINISHED)
        assertEquals(ReviewTier.HIDDEN, section.tier)
        assertEquals(true, section.needsFallback)
        assertEquals("review.fallback.finished", section.textKey)
    }

    @Test
    fun `连续一天不构成连续两天才上屏`() {
        val oneDay = compose(stats(streak = 1)).sections.on(ReviewDimension.STREAK)
        assertEquals(ReviewTier.HIDDEN, oneDay.tier)
        assertEquals(true, oneDay.needsFallback)

        val twoDay = compose(stats(streak = 2)).sections.on(ReviewDimension.STREAK)
        assertEquals(ReviewTier.PRIMARY, twoDay.tier)
        assertEquals(false, twoDay.needsFallback)
        assertEquals("2", twoDay.formattedValue)
    }

    @Test
    fun `摘录十万条原样上屏不折万`() {
        val section = compose(stats(quotes = 100_000)).sections.on(ReviewDimension.QUOTES)
        assertEquals(false, section.needsFallback)
        assertEquals("100000", section.formattedValue)
        assertEquals("条", section.unit)
    }

    @Test
    fun `书签两条落兜底键`() {
        val section = compose(stats(bookmarks = 2)).sections.on(ReviewDimension.BOOKMARKS)
        assertEquals(ReviewTier.HIDDEN, section.tier)
        assertEquals(true, section.needsFallback)
        assertEquals("review.fallback.bookmarks", section.textKey)
    }

    @Test
    fun `夜间占比百分百正常上屏`() {
        val section = compose(stats(night = 1.0)).sections.on(ReviewDimension.NIGHT)
        assertEquals(false, section.needsFallback)
        assertEquals("100%", section.formattedValue)
        assertEquals(ReviewDirection.NO_COMPARISON, section.comparison)
    }

    @Test
    fun `夜间占比两成以下落兜底`() {
        val section = compose(stats(night = 0.10)).sections.on(ReviewDimension.NIGHT)
        assertEquals(ReviewTier.HIDDEN, section.tier)
        assertEquals(true, section.needsFallback)
        assertEquals("review.fallback.night", section.textKey)
    }

    @Test
    fun `夜间占比越界落兜底并留痕`() {
        val result = compose(stats(night = 1.5))
        val section = result.sections.on(ReviewDimension.NIGHT)
        assertEquals(ReviewTier.HIDDEN, section.tier)
        assertEquals(true, section.needsFallback)
        assertTrue(result.traces.isNotEmpty())
    }

    @Test
    fun `八维度全缺失落全部缺失并整卡引导`() {
        val result = compose(stats())

        assertEquals(true, result.verdict is ReviewVerdict.AllMissing)
        assertEquals(true, result.isOnboardingDegraded)
        assertEquals(1, result.sections.size)
        assertEquals(1, result.sectionCount)
        assertEquals(MonthlyReviewComposer.ONBOARDING_TITLE_KEY, result.cardTextKey)
        assertEquals(MonthlyReviewComposer.ONBOARDING_CTA_KEY, result.sections.first().textKey)
        assertEquals(true, result.sections.first().needsFallback)
    }

    @Test
    fun `全零上报整卡引导但结论非全部缺失`() {
        val result = compose(
            stats(minutes = 0, finished = 0, reading = 0, streak = 0,
                quotes = 0, bookmarks = 0, night = 0.0, covered = 0),
        )

        assertEquals(true, result.verdict is ReviewVerdict.Normal)
        assertEquals(true, result.isOnboardingDegraded)
        assertEquals(1, result.sections.size)
        assertEquals(MonthlyReviewComposer.ONBOARDING_TITLE_KEY, result.cardTextKey)
    }

    @Test
    fun `月份空串斜杠十三未来月均不可受理`() {
        val cases = listOf(
            "" to null,
            "2026/11" to null,
            "2026-13" to null,
            "2026-12" to "2026-11",
        )
        for ((month, reference) in cases) {
            val result = compose(stats(minutes = 60), month = month, reference = reference)
            assertEquals(true, result.verdict is ReviewVerdict.Invalid)
            assertEquals(0, result.sections.size)
            assertEquals(0, result.sectionCount)
            assertEquals(false, result.isOnboardingDegraded)
        }
    }

    @Test
    fun `无参考月不做未来月判定`() {
        val result = compose(stats(), month = "2026-12")
        assertEquals(true, result.verdict is ReviewVerdict.AllMissing)
        assertEquals(false, result.verdict is ReviewVerdict.Invalid)
    }

    @Test
    fun `参考月畸形留痕并跳过未来月判定`() {
        val result = compose(stats(minutes = 60, finished = 2), reference = "bad-month")
        assertEquals(true, result.verdict is ReviewVerdict.PartialMissing)
        assertTrue(result.traces.any { it.kind == "reference-malformed" })
    }

    @Test
    fun `环比上升下降持平三向`() {
        val up = compose(stats(minutes = 200), previous = stats(minutes = 100))
        assertEquals(ReviewDirection.UP, up.sections.on(ReviewDimension.MINUTES).comparison)

        val down = compose(stats(minutes = 100), previous = stats(minutes = 1000))
        assertEquals(ReviewDirection.DOWN, down.sections.on(ReviewDimension.MINUTES).comparison)

        val flat = compose(stats(minutes = 120), previous = stats(minutes = 120))
        assertEquals(ReviewDirection.FLAT, flat.sections.on(ReviewDimension.MINUTES).comparison)
    }

    @Test
    fun `上月整份缺失全部维度无对比`() {
        val result = compose(
            stats(minutes = 60, finished = 2, streak = 3, covered = 4,
                reading = 1, quotes = 5, bookmarks = 5, night = 0.3),
            previous = null,
        )
        assertTrue(result.sections.all { it.comparison == ReviewDirection.NO_COMPARISON })
    }

    @Test
    fun `上月真实上报零基准不算缺失标上升`() {
        val result = compose(stats(minutes = 100), previous = stats(minutes = 0))
        assertEquals(ReviewDirection.UP, result.sections.on(ReviewDimension.MINUTES).comparison)
    }

    @Test
    fun `部分缺失结论回传缺失维度清单`() {
        val result = compose(stats(minutes = 60, finished = 2))
        val partial = asPartial(result)

        assertEquals(6, partial.missing.size)
        assertTrue(ReviewDimension.STREAK in partial.missing)
        assertTrue(ReviewDimension.NIGHT in partial.missing)
        assertEquals(ReviewTier.PRIMARY, result.sections.on(ReviewDimension.MINUTES).tier)
    }

    @Test
    fun `新用户忽略上月入参全部无对比`() {
        val result = compose(
            stats(minutes = 200, finished = 3),
            previous = stats(minutes = 500, finished = 9),
            isNewUser = true,
        )
        assertTrue(result.sections.all { it.comparison == ReviewDirection.NO_COMPARISON })
    }

    @Test
    fun `同一份输入两次调用逐项相等`() {
        val current = stats(minutes = 75, finished = 3, streak = 5, night = 0.45)
        val first = compose(current, previous = stats(minutes = 40))
        val second = compose(current, previous = stats(minutes = 40))

        fun fingerprint(r: MonthlyReviewResult) = r.sections.map {
            listOf(it.textKey, it.formattedValue, it.tier.name, it.comparison.name)
        }
        assertEquals(fingerprint(first), fingerprint(second))
        assertEquals(first.verdict::class, second.verdict::class)
    }

    @Test
    fun `覆盖书籍与在读本数一为门槛零落兜底`() {
        val zero = compose(stats(covered = 0, reading = 0))
        assertEquals(ReviewTier.HIDDEN, zero.sections.on(ReviewDimension.COVERED).tier)
        assertEquals(ReviewTier.HIDDEN, zero.sections.on(ReviewDimension.READING).tier)

        val one = compose(stats(covered = 1, reading = 1))
        assertEquals(ReviewTier.PRIMARY, one.sections.on(ReviewDimension.COVERED).tier)
        assertEquals(ReviewTier.PRIMARY, one.sections.on(ReviewDimension.READING).tier)
    }

    @Test
    fun `不可受理结论带原因且留痕不抛异常`() {
        val result = compose(stats(), month = "not-a-month")
        val invalid = result.verdict as ReviewVerdict.Invalid
        assertTrue(invalid.reason.isNotBlank())
        assertEquals(0, result.traces.size)
    }
}
