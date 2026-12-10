package io.legado.app.core.srsreview

import io.legado.app.core.srsreview.item.IntervalScheduler
import io.legado.app.core.srsreview.item.ReviewItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 间隔调度测试：覆盖低分重置与 lapses 递增、ease 上下夹紧、首答 1 天、
 * ×ease 增长取整、365 天上限、dueAtMs 计算、grade 夹紧。
 */
class IntervalSchedulerTest {

    private val nowMs = 1_700_000_000_000L
    private val dayMs = 86_400_000L

    private fun newItem(interval: Int, ease: Float, lapses: Int = 0) =
        ReviewItem(id = "1", term = "word", ease = ease, intervalDays = interval, dueAtMs = 0L, lapses = lapses)

    // grade<3：间隔重置为 1 天
    @Test
    fun `low grade resets interval to one day`() {
        val next = IntervalScheduler.next(newItem(10, 2.5f, lapses = 2), 1, nowMs)
        assertEquals(1, next.intervalDays)
    }

    // grade<3：lapses +1
    @Test
    fun `low grade increments lapses`() {
        val next = IntervalScheduler.next(newItem(10, 2.5f, lapses = 2), 2, nowMs)
        assertEquals(3, next.lapses)
    }

    // grade<3：ease 下调 0.2
    @Test
    fun `low grade lowers ease`() {
        val next = IntervalScheduler.next(newItem(10, 2.5f, 0), 1, nowMs)
        assertEquals(2.3f, next.ease, 0.0001f)
    }

    // ease 下限夹紧 1.3
    @Test
    fun `ease clamped to lower bound`() {
        val next = IntervalScheduler.next(newItem(1, 1.35f, 0), 0, nowMs)
        assertEquals(1.3f, next.ease, 0.0001f)
    }

    // ease 上限夹紧 2.8
    @Test
    fun `ease clamped to upper bound`() {
        val next = IntervalScheduler.next(newItem(10, 2.75f, 0), 5, nowMs)
        assertEquals(2.8f, next.ease, 0.0001f)
    }

    // 首答（intervalDays==0）取 1 天
    @Test
    fun `first answer schedules one day`() {
        val next = IntervalScheduler.next(newItem(0, 2.5f, 0), 4, nowMs)
        assertEquals(1, next.intervalDays)
    }

    // ×ease 增长取整：1 × 2.6 四舍五入为 3
    @Test
    fun `interval grows rounded by ease`() {
        val next = IntervalScheduler.next(newItem(1, 2.5f, 0), 4, nowMs)
        assertEquals(3, next.intervalDays)
    }

    // 365 天上限：大间隔不超长
    @Test
    fun `interval capped at 365 days`() {
        val next = IntervalScheduler.next(newItem(300, 2.8f, 0), 5, nowMs)
        assertEquals(365, next.intervalDays)
    }

    // dueAtMs = nowMs + 间隔 × 一天毫秒
    @Test
    fun `dueAtMs computed from nowMs and interval`() {
        val next = IntervalScheduler.next(newItem(1, 2.0f, 0), 4, nowMs)
        assertEquals(nowMs + next.intervalDays * dayMs, next.dueAtMs)
    }

    // grade 夹紧：越界负档按低分处理，重置且 lapses 递增
    @Test
    fun `negative grade clamped as hard`() {
        val next = IntervalScheduler.next(newItem(10, 2.5f, 1), -5, nowMs)
        assertEquals(1, next.intervalDays)
        assertEquals(2, next.lapses)
    }

    // grade 夹紧：越界高档不溢出，间隔照常增长
    @Test
    fun `high grade clamped`() {
        val next = IntervalScheduler.next(newItem(10, 2.5f, 0), 9, nowMs)
        assertTrue(next.intervalDays > 10)
    }

    // grade 3 中性：ease 不变，间隔继续增长
    @Test
    fun `neutral grade keeps ease`() {
        val next = IntervalScheduler.next(newItem(2, 2.5f, 0), 3, nowMs)
        assertEquals(2.5f, next.ease, 0.0001f)
    }
}
