package io.legado.app.core.stats

import io.legado.app.core.stats.aggregate.DailyRollup
import io.legado.app.core.stats.aggregate.SpanAggregator
import io.legado.app.core.stats.aggregate.StreakCounter
import io.legado.app.core.stats.aggregate.SummaryBuilder
import io.legado.app.core.stats.model.DailyBucket
import io.legado.app.core.stats.model.ReadingSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * aggregate 包聚合规则单测（纯 JVM，只用 org.junit；不引 kotlin.test、不读系统钟）。
 * 时间一律用纪元毫秒常量构造，日长取 86_400_000ms；编译与执行留待云端 CI。
 */
class StatsAggregateTest {

    private companion object {
        /** 一日毫秒数。 */
        const val DAY: Long = 86_400_000L

        /** 一分钟毫秒数。 */
        const val MIN: Long = 60_000L
    }

    // ---- SpanAggregator ----

    /** 1：不同书两段不可并，各自入表。 */
    @Test
    fun `不同书两段各自入表`() {
        val agg = SpanAggregator()
        agg.add(ReadingSpan("b1", 0L, 1_000L, 10))
        agg.add(ReadingSpan("b2", 2_000L, 3_000L, 20))
        assertEquals(2, agg.spans().size)
    }

    /** 2：同书且空当 30 秒，合并为一段。 */
    @Test
    fun `同书相邻半分钟内合并`() {
        val agg = SpanAggregator()
        agg.add(ReadingSpan("b1", 0L, 1_000L, 10))
        agg.add(ReadingSpan("b1", 30_000L, 2_000L, 20))
        assertEquals(1, agg.spans().size)
    }

    /** 3：合并段边界取最小起点 / 最大终点，字数累加。 */
    @Test
    fun `合并段边界外扩字数累加`() {
        val agg = SpanAggregator()
        agg.add(ReadingSpan("b1", 5_000L, 6_000L, 10))
        agg.add(ReadingSpan("b1", 1_000L, 2_000L, 20))
        val merged = agg.spans().single()
        assertEquals(1_000L, merged.startMs)
        assertEquals(6_000L, merged.endMs)
        assertEquals(30, merged.chars)
    }

    /** 4：先加晚段再加早段，出口仍按起点升序。 */
    @Test
    fun `出口区间按起点升序`() {
        val agg = SpanAggregator()
        agg.add(ReadingSpan("b2", 9_000L, 9_500L, 5))
        agg.add(ReadingSpan("b1", 1_000L, 1_500L, 5))
        val spans = agg.spans()
        assertEquals(1_000L, spans.first().startMs)
        assertEquals(9_000L, spans.last().startMs)
    }

    /** 5：totalMs 合计各段时长，零时长不计。 */
    @Test
    fun `总时长合计各段`() {
        val agg = SpanAggregator()
        agg.add(ReadingSpan("b1", 0L, 3_000L, 10))
        agg.add(ReadingSpan("b2", 10_000L, 14_000L, 10))
        agg.add(ReadingSpan("b3", 20_000L, 20_000L, 10))
        assertEquals(7_000L, agg.totalMs())
    }

    // ---- DailyRollup ----

    /** 6：单日区间归出一个当日桶。 */
    @Test
    fun `单日区间归一桶`() {
        val buckets = DailyRollup.rollup(
            listOf(ReadingSpan("b1", DAY + 10 * MIN, DAY + 40 * MIN, 300)),
        )
        assertEquals(1, buckets.size)
        assertEquals(1, buckets.first().dayIndex)
        assertEquals(30, buckets.first().minutes)
        assertEquals(300, buckets.first().chars)
        assertEquals(1, buckets.first().books)
    }

    /** 7：跨零点区间切成相邻两日两半，不整段计入单日。 */
    @Test
    fun `跨天区间切两桶`() {
        val spans = listOf(
            ReadingSpan("b1", DAY - 30 * MIN, DAY + 30 * MIN, 600),
        )
        val buckets = DailyRollup.rollup(spans)
        assertEquals(2, buckets.size)
        assertEquals(0, buckets[0].dayIndex)
        assertEquals(1, buckets[1].dayIndex)
        assertEquals(30, buckets[0].minutes)
        assertEquals(30, buckets[1].minutes)
    }

    /** 8：乱序入参，出口日桶按 dayIndex 升序。 */
    @Test
    fun `日桶按日序升序`() {
        val buckets = DailyRollup.rollup(
            listOf(
                ReadingSpan("b1", 2 * DAY + 5 * MIN, 2 * DAY + 20 * MIN, 100),
                ReadingSpan("b1", DAY + 5 * MIN, DAY + 20 * MIN, 100),
                ReadingSpan("b1", 5 * MIN, 20 * MIN, 100),
            ),
        )
        assertEquals(listOf(0, 1, 2), buckets.map { it.dayIndex })
    }

    /** 9：倒置 / 零时长区间不出桶。 */
    @Test
    fun `坏区间被跳过不出桶`() {
        val buckets = DailyRollup.rollup(
            listOf(
                ReadingSpan("b1", 9 * DAY, 2 * DAY, 100),
                ReadingSpan("b2", 3 * DAY, 3 * DAY, 100),
            ),
        )
        assertEquals(0, buckets.size)
    }

    /** 10：同日两本书，books 按书号去重为 2。 */
    @Test
    fun `同日书籍数去重`() {
        val buckets = DailyRollup.rollup(
            listOf(
                ReadingSpan("b1", 5 * MIN, 20 * MIN, 100),
                ReadingSpan("b2", 30 * MIN, 50 * MIN, 100),
                ReadingSpan("b1", 60 * MIN, 70 * MIN, 100),
            ),
        )
        assertEquals(1, buckets.size)
        assertEquals(2, buckets.first().books)
    }

    // ---- StreakCounter ----

    /** 11：单日活跃，连续天数为 1。 */
    @Test
    fun `单日活跃连续为一`() {
        assertEquals(1, StreakCounter.streak(listOf(DailyBucket(3, 20, 100, 1))))
    }

    /** 12：相邻三日均活跃，连续天数为 3。 */
    @Test
    fun `相邻三日连续为三`() {
        val buckets = listOf(
            DailyBucket(1, 20, 100, 1),
            DailyBucket(2, 15, 100, 1),
            DailyBucket(3, 25, 100, 1),
        )
        assertEquals(3, StreakCounter.streak(buckets))
    }

    /** 13：中间一日零分钟，连续串被打断。 */
    @Test
    fun `零分钟桶打断连续串`() {
        val buckets = listOf(
            DailyBucket(1, 20, 100, 1),
            DailyBucket(2, 0, 0, 0),
            DailyBucket(3, 20, 100, 1),
        )
        assertEquals(1, StreakCounter.streak(buckets))
    }

    /** 14：缺一天（日序不相邻），连续串同样打断。 */
    @Test
    fun `缺日打断连续串`() {
        val buckets = listOf(
            DailyBucket(1, 20, 100, 1),
            DailyBucket(3, 20, 100, 1),
        )
        assertEquals(1, StreakCounter.streak(buckets))
    }

    /** 15：空表连续天数为 0。 */
    @Test
    fun `空表连续为零`() {
        assertEquals(0, StreakCounter.streak(emptyList()))
    }

    // ---- SummaryBuilder ----

    /** 16：总分钟 / 总字数求和，最佳日取最大分钟数。 */
    @Test
    fun `汇总求和与最佳日`() {
        val buckets = listOf(
            DailyBucket(1, 20, 300, 1),
            DailyBucket(2, 45, 500, 1),
            DailyBucket(3, 10, 100, 1),
        )
        val summary = SummaryBuilder.summarize(buckets, books = 2)
        assertEquals(75, summary.totalMinutes)
        assertEquals(900L, summary.totalChars)
        assertEquals(45, summary.bestDayMinutes)
        assertEquals(2, summary.totalBooks)
    }

    /** 17：空表汇总最佳日与连续天数均为 0。 */
    @Test
    fun `空表汇总归零`() {
        val summary = SummaryBuilder.summarize(emptyList(), books = 0)
        assertEquals(0, summary.totalMinutes)
        assertEquals(0L, summary.totalChars)
        assertEquals(0, summary.bestDayMinutes)
        assertEquals(0, summary.streakDays)
    }

    /** 18：连续天数委托计数器，断档后取最长一段。 */
    @Test
    fun `汇总连续天数取自计数器`() {
        val buckets = listOf(
            DailyBucket(1, 20, 100, 1),
            DailyBucket(2, 20, 100, 1),
            DailyBucket(4, 20, 100, 1),
            DailyBucket(5, 20, 100, 1),
            DailyBucket(6, 20, 100, 1),
        )
        val summary = SummaryBuilder.summarize(buckets, books = 1)
        assertEquals(3, summary.streakDays)
    }
}
