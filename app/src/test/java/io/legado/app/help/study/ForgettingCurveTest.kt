package io.legado.app.help.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 遗忘曲线调度算法验收：阶梯单调性、lapse 回退、到期过滤与升序、通知门槛、稳定选序、跨零点免打扰。
 * 全部时间由构造的固定 epoch ms 注入，不读系统时钟。
 */
class ForgettingCurveTest {

    private companion object {
        const val MINUTE_MS: Long = 60_000L
        const val DAY_MS: Long = 24 * 60 * MINUTE_MS
    }

    private fun item(
        key: String,
        lastReviewMs: Long,
        reviewCount: Int,
        lapses: Int = 0,
        addedAtMs: Long = 0L
    ) = ReviewItem(key, addedAtMs, lastReviewMs, reviewCount, lapses)

    @Test
    fun `interval ladder is non decreasing and first rung is minimum for reviewCount 0 to 8`() {
        val series = (0..8).map { ForgettingCurve.nextIntervalMs(reviewCount = it, lapses = 0) }

        for (i in 1..series.lastIndex) {
            assertTrue("档位 $i 不得短于前一档", series[i] >= series[i - 1])
        }
        assertEquals("首档应是全序列最小值", series.first(), series.minOrNull())
        assertEquals(10L * MINUTE_MS, series[0])
        assertEquals(30L * DAY_MS, series[6])
        assertEquals(30L * DAY_MS, series[7])
        assertEquals(30L * DAY_MS, series[8])
    }

    @Test
    fun `each lapse drops one rung and never goes below first rung or negative`() {
        val withoutLapse = ForgettingCurve.nextIntervalMs(reviewCount = 3, lapses = 0)
        val oneLapse = ForgettingCurve.nextIntervalMs(reviewCount = 3, lapses = 1)

        assertTrue("一次遗忘应回退一档、间隔变短", oneLapse < withoutLapse)
        assertTrue("回退后不得短于首档", oneLapse >= ForgettingCurve.nextIntervalMs(0, 0))
        assertTrue("间隔不得为负", oneLapse > 0)

        val deepLapse = ForgettingCurve.nextIntervalMs(reviewCount = 0, lapses = 5)
        assertEquals("遗忘次数超过复习次数时停在首档", ForgettingCurve.nextIntervalMs(0, 0), deepLapse)
        assertTrue("深回退间隔仍不为负", deepLapse > 0)
    }

    @Test
    fun `dueItems returns only overdue items sorted ascending by due time`() {
        val now = 10L * DAY_MS
        val fresh = item(key = "fresh", lastReviewMs = now, reviewCount = 1)
        val soon = item(key = "soon", lastReviewMs = now - 3L * DAY_MS, reviewCount = 3)
        val dueAnchor = item(key = "anchor", lastReviewMs = 0L, reviewCount = 0, addedAtMs = 0L)
        val dueExactly = item(key = "exact", lastReviewMs = now - DAY_MS, reviewCount = 1)

        val result = ForgettingCurve.dueItems(listOf(fresh, soon, dueExactly, dueAnchor), now)
        assertEquals(listOf("anchor", "exact"), result.map { it.key })

        val dueTimes = result.map { it.lastReviewMs + ForgettingCurve.nextIntervalMs(it.reviewCount, it.lapses) }
        assertEquals("到期时间升序", dueTimes.sorted(), dueTimes)
    }

    @Test
    fun `shouldNotify fires only when three or more items became due within last seven days`() {
        val now = 10L * DAY_MS
        // reviewCount=1 对应 1 天间隔；lastReviewMs = 到期时间 - 1 天
        val fresh1 = item(key = "f1", lastReviewMs = now - 2L * DAY_MS, reviewCount = 1)
        val fresh2 = item(key = "f2", lastReviewMs = now - 3L * DAY_MS, reviewCount = 1)
        val fresh3 = item(key = "f3", lastReviewMs = now - 4L * DAY_MS, reviewCount = 1)
        val stale = item(key = "old", lastReviewMs = now - 11L * DAY_MS, reviewCount = 1)

        assertFalse("7 天内仅 2 条到期不推送", ForgettingCurve.shouldNotify(listOf(fresh1, fresh2), now))
        assertFalse("陈年旧账不计入门槛：2 条新到期 + 1 条窗口外仍不推送",
            ForgettingCurve.shouldNotify(listOf(fresh1, fresh2, stale), now))
        assertTrue("7 天内满 3 条到期才推送", ForgettingCurve.shouldNotify(listOf(fresh1, fresh2, fresh3), now))
    }

    @Test
    fun `selectForNotify keeps a stable deterministic order for the same batch`() {
        val now = 10L * DAY_MS
        val items = listOf(
            item(key = "b", lastReviewMs = now - 2L * DAY_MS, reviewCount = 1),
            item(key = "a", lastReviewMs = now - 2L * DAY_MS, reviewCount = 1),
            item(key = "c", lastReviewMs = now - 3L * DAY_MS, reviewCount = 1),
            item(key = "future", lastReviewMs = now, reviewCount = 1)
        )

        val first = ForgettingCurve.selectForNotify(items, now)
        val second = ForgettingCurve.selectForNotify(items, now)
        assertEquals("同一批数据两次选出的名单必须一致", first.map { it.key }, second.map { it.key })
        assertEquals("同日按 key 字典序兜底、到期早者在前", listOf("c", "a", "b"), first.map { it.key })

        val limited = ForgettingCurve.selectForNotify(items, now, limit = 2)
        assertEquals(2, limited.size)
    }

    @Test
    fun `quiet hours cover late night and early morning across midnight but not noon`() {
        fun hourMs(hour: Int): Long = hour * 3_600_000L

        assertTrue("23:00 在免打扰内", ForgettingCurve.isWithinQuietHours(hourMs(23)))
        assertTrue("07:00 在免打扰内", ForgettingCurve.isWithinQuietHours(hourMs(7)))
        assertFalse("12:00 不在免打扰内", ForgettingCurve.isWithinQuietHours(hourMs(12)))
        assertTrue("00:30 跨零点后仍在免打扰内", ForgettingCurve.isWithinQuietHours(30L * 60_000L))
        assertFalse("08:00 整点已离开免打扰", ForgettingCurve.isWithinQuietHours(hourMs(8)))
    }
}
