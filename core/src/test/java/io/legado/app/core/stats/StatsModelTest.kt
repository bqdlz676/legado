package io.legado.app.core.stats

import io.legado.app.core.stats.model.DailyBucket
import io.legado.app.core.stats.model.Milestone
import io.legado.app.core.stats.model.MilestoneKind
import io.legado.app.core.stats.model.ReadingSpan
import io.legado.app.core.stats.model.StatsSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * model 包纯数据件单测（纯 JVM，只用 org.junit；不引 kotlin.test、不读系统钟）。
 * 每条用例标注改坏哪条生产规则会让它红；编译与执行留待云端 CI，本文件不本地跑。
 */
class StatsModelTest {

    // ---- ReadingSpan.durationMs ----

    /** 1：正常区间时长 = 终点 - 起点。 */
    @Test
    fun `正常区间时长等于终点减起点`() {
        val span = ReadingSpan("b1", 1_000L, 3_700L, 120)
        assertEquals(2_700L, span.durationMs)
    }

    /** 2：起点终点相同，零时长归 0。 */
    @Test
    fun `零时长区间归零`() {
        val span = ReadingSpan("b1", 5_000L, 5_000L, 10)
        assertEquals(0L, span.durationMs)
    }

    /** 3：终点早于起点（倒置），时长归 0 而非负。 */
    @Test
    fun `倒置区间时长归零不取负`() {
        val span = ReadingSpan("b1", 9_000L, 2_000L, 10)
        assertEquals(0L, span.durationMs)
    }

    // ---- ReadingSpan.mergeable ----

    /** 4：同书且空当恰为 60 秒，落在边界内可并。 */
    @Test
    fun `同书空当恰好六十秒可并`() {
        val a = ReadingSpan("b1", 0L, 1_000L, 10)
        val b = ReadingSpan("b1", 61_000L, 62_000L, 20)
        assertTrue(a.mergeable(b))
    }

    /** 5：同书但空当超过 60 秒，不可并。 */
    @Test
    fun `同书空当超六十秒不可并`() {
        val a = ReadingSpan("b1", 0L, 1_000L, 10)
        val b = ReadingSpan("b1", 62_001L, 63_000L, 20)
        assertFalse(a.mergeable(b))
    }

    /** 6：书号不同，空当再短也不可并。 */
    @Test
    fun `不同书不可并`() {
        val a = ReadingSpan("b1", 0L, 1_000L, 10)
        val b = ReadingSpan("b2", 2_000L, 3_000L, 20)
        assertFalse(a.mergeable(b))
    }

    /** 7：两段互相重叠，空当按 0 计，可并。 */
    @Test
    fun `重叠区间可并`() {
        val a = ReadingSpan("b1", 0L, 5_000L, 10)
        val b = ReadingSpan("b1", 3_000L, 8_000L, 20)
        assertTrue(a.mergeable(b))
    }

    /** 8：入参倒序（other 在前）仍能识别相邻可并。 */
    @Test
    fun `倒序入参相邻仍可并`() {
        val later = ReadingSpan("b1", 100_000L, 101_000L, 10)
        val earlier = ReadingSpan("b1", 0L, 40_000L, 20)
        assertTrue(later.mergeable(earlier))
    }

    /** 9：自定义更大空当阈值时，超限区间转为可并。 */
    @Test
    fun `自定义空当阈值放宽可并`() {
        val a = ReadingSpan("b1", 0L, 1_000L, 10)
        val b = ReadingSpan("b1", 120_000L, 121_000L, 20)
        assertFalse(a.mergeable(b))
        assertTrue(a.mergeable(b, gapMs = 120_000L))
    }

    // ---- DailyBucket.plus ----

    /** 10：同日桶三项逐项累加，日序不变。 */
    @Test
    fun `同日桶相加逐项累加`() {
        val a = DailyBucket(7, 20, 300, 1)
        val b = DailyBucket(7, 15, 120, 2)
        val sum = a.plus(b)
        assertEquals(7, sum.dayIndex)
        assertEquals(35, sum.minutes)
        assertEquals(420, sum.chars)
        assertEquals(3, sum.books)
    }

    /** 11：异日桶相加抛 IllegalArgumentException，不静默混桶。 */
    @Test
    fun `异日桶相加抛异常`() {
        val a = DailyBucket(7, 20, 300, 1)
        val b = DailyBucket(8, 15, 120, 1)
        assertThrows(IllegalArgumentException::class.java) { a.plus(b) }
    }

    // ---- Milestone / StatsSummary ----

    /** 12：未达成里程碑 reachedAtMs 为 null。 */
    @Test
    fun `未达成里程碑时刻为 null`() {
        val m = Milestone("minutes_100", MilestoneKind.Minutes, 100L, null)
        assertNull(m.reachedAtMs)
    }

    /** 13：达成里程碑回填时刻，类别与阈值原样保留。 */
    @Test
    fun `达成里程碑回填时刻`() {
        val m = Milestone("books_10", MilestoneKind.Books, 10L, 1_700_000_000_000L)
        assertEquals(MilestoneKind.Books, m.kind)
        assertEquals(10L, m.threshold)
        assertEquals(1_700_000_000_000L, m.reachedAtMs)
    }

    /** 14：摘要五个标量字段可原样读出。 */
    @Test
    fun `摘要标量字段可读`() {
        val summary = StatsSummary(totalMinutes = 180, totalChars = 5_400L, totalBooks = 3, streakDays = 6, bestDayMinutes = 90)
        assertEquals(180, summary.totalMinutes)
        assertEquals(5_400L, summary.totalChars)
        assertEquals(3, summary.totalBooks)
        assertEquals(6, summary.streakDays)
        assertEquals(90, summary.bestDayMinutes)
    }
}
