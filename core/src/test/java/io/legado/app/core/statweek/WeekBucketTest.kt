package io.legado.app.core.statweek.weekbucket

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 周桶归集纯函数单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：空记录空表、同日多段累加、跨周溢出归并相邻两周、首末周之间空桶保留、负时长钳 0
 * 留痕不进桶、偏移越界钳制、周起始越界钳制、周标签与 7 日键、来源 id 去重、零时长成桶。
 * 偏移秒数入参化，不读系统钟。
 */
class WeekBucketTestLegacy {

    private companion object {
        const val DAY_MS: Long = 86_400_000L
        /** UTC+8 偏移秒数，用于本地日界用例。 */
        const val PLUS_EIGHT: Int = 8 * 3_600
    }

    /** 由本地墙钟时刻反推纪元毫秒；测试内固定算术，不引时钟库。 */
    private fun epoch(dayIndex: Long, hour: Int, minute: Int, second: Int, offsetSec: Int): Long =
        dayIndex * DAY_MS + hour * 3_600_000L + minute * 60_000L + second * 1_000L - offsetSec * 1_000L

    private fun record(sourceId: String, bookId: String, startMs: Long, endMs: Long) =
        WeekRecord(sourceId = sourceId, bookId = bookId, startMs = startMs, endMs = endMs)

    /** 取归集成功分支；非 Bucketed 直接失败。 */
    private fun asBucketed(outcome: WeekBucketer.BucketOutcome): WeekBucketer.BucketOutcome.Bucketed =
        when (outcome) {
            is WeekBucketer.BucketOutcome.Bucketed -> outcome
            else -> error("期望 Bucketed 分支，实际：${outcome::class.simpleName}")
        }

    @Test
    fun `空记录返回空归集表`() {
        val outcome = WeekBucketer.bucket(emptyList())
        assertTrue(outcome is WeekBucketer.BucketOutcome.NoRecords)
    }

    @Test
    fun `同日单段落入首周且来源留痕`() {
        val rec = record("s1", "b", epoch(0, 10, 0, 0, 0), epoch(0, 10, 30, 0, 0))
        val folded = asBucketed(WeekBucketer.bucket(listOf(rec)))
        assertEquals(1, folded.buckets.size)
        assertEquals(1_800_000L, folded.buckets[0].totalMs)
        assertEquals(listOf("s1"), folded.buckets[0].sourceIds)
        assertFalse(folded.buckets[0].empty)
    }

    @Test
    fun `跨周记录溢出份额归并到相邻两周`() {
        // 本地周日 23:30 读到次周一 00:10：前 30 分钟归上周，后 10 分钟归本周。
        val rec = record(
            "s1", "b",
            epoch(3, 23, 30, 0, 0),
            epoch(4, 0, 10, 0, 0),
        )
        val folded = asBucketed(WeekBucketer.bucket(listOf(rec)))
        assertEquals(2, folded.buckets.size)
        assertEquals(1_800_000L, folded.buckets[0].totalMs)
        assertEquals(600_000L, folded.buckets[1].totalMs)
        assertEquals(2_400_000L, folded.buckets[0].totalMs + folded.buckets[1].totalMs)
    }

    @Test
    fun `首末记录周之间的空白周保留为空桶`() {
        // day0 属上周，day11 属下下周；中间整周无份额，仍须发出空桶。
        val a = record("s1", "b", epoch(0, 10, 0, 0, 0), epoch(0, 10, 10, 0, 0))
        val b = record("s2", "b", epoch(11, 10, 0, 0, 0), epoch(11, 10, 10, 0, 0))
        val folded = asBucketed(WeekBucketer.bucket(listOf(a, b)))
        assertEquals(3, folded.buckets.size)
        assertTrue(folded.buckets[1].empty)
        assertEquals(0L, folded.buckets[1].totalMs)
        assertTrue(folded.buckets[1].sourceIds.isEmpty())
    }

    @Test
    fun `负时长钳 0 留痕且不进桶`() {
        val rec = record("s1", "b", epoch(0, 10, 0, 0, 0), epoch(0, 9, 0, 0, 0))
        val folded = asBucketed(WeekBucketer.bucket(listOf(rec)))
        assertTrue(folded.buckets.isEmpty())
        assertEquals(1, folded.traces.size)
        assertEquals(WeekBucketer.REASON_NEGATIVE_DURATION, folded.traces[0].reason)
        assertEquals(0L, folded.traces[0].clampedMs)
    }

    @Test
    fun `偏移越界钳制并留痕`() {
        val rec = record("s1", "b", epoch(0, 10, 0, 0, 0), epoch(0, 10, 30, 0, 0))
        val folded = asBucketed(WeekBucketer.bucket(listOf(rec), offsetSeconds = 99 * 3_600))
        assertTrue(folded.traces.any { it.reason == WeekBucketer.REASON_OFFSET_CLAMPED })
    }

    @Test
    fun `周起始越界钳制并留痕`() {
        val rec = record("s1", "b", epoch(0, 10, 0, 0, 0), epoch(0, 10, 30, 0, 0))
        val folded = asBucketed(WeekBucketer.bucket(listOf(rec), weekStart = 9))
        assertTrue(folded.traces.any { it.reason == WeekBucketer.REASON_WEEK_START_CLAMPED })
    }

    @Test
    fun `周桶标签与七日键对齐`() {
        val rec = record("s1", "b", epoch(0, 10, 0, 0, PLUS_EIGHT), epoch(0, 10, 30, 0, PLUS_EIGHT))
        val folded = asBucketed(WeekBucketer.bucket(listOf(rec), offsetSeconds = PLUS_EIGHT))
        val bucket = folded.buckets[0]
        assertEquals(7, bucket.dayKeys.size)
        assertEquals(bucket.weekLabel, bucket.dayKeys[0])
    }

    @Test
    fun `同日两段时长累加进同一周桶`() {
        val r1 = record("s1", "b", epoch(0, 10, 0, 0, 0), epoch(0, 10, 20, 0, 0))
        val r2 = record("s2", "b", epoch(0, 11, 0, 0, 0), epoch(0, 11, 20, 0, 0))
        val folded = asBucketed(WeekBucketer.bucket(listOf(r1, r2)))
        assertEquals(1, folded.buckets.size)
        assertEquals(2_400_000L, folded.buckets[0].totalMs)
    }

    @Test
    fun `同一来源重复贡献到同周桶时来源 id 去重`() {
        val r1 = record("s1", "b", epoch(0, 10, 0, 0, 0), epoch(0, 10, 20, 0, 0))
        val r2 = record("s1", "b", epoch(0, 11, 0, 0, 0), epoch(0, 11, 20, 0, 0))
        val folded = asBucketed(WeekBucketer.bucket(listOf(r1, r2)))
        assertEquals(1, folded.buckets[0].sourceIds.size)
    }

    @Test
    fun `零时长记录落为非空桶但累计为 0`() {
        val at = epoch(0, 10, 0, 0, 0)
        val rec = record("s1", "b", at, at)
        val folded = asBucketed(WeekBucketer.bucket(listOf(rec)))
        assertFalse(folded.buckets[0].empty)
        assertEquals(0L, folded.buckets[0].totalMs)
    }
}
