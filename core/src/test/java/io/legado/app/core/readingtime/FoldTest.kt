package io.legado.app.core.readingtime.fold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 时长归集纯函数单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：空记录空表、同日多段累加、跨零点切分、跨整日三段切分、负时长钳 0 留痕不进桶、
 * 异书同日分桶、偏移越界钳制、日键换算、来源 id 去重、零时长落桶。偏移秒数入参化，不读系统钟。
 */
class FoldTestLegacy {

    private companion object {
        const val DAY_MS: Long = 86_400_000L
        /** UTC+8 偏移秒数，用于本地日界用例。 */
        const val PLUS_EIGHT: Int = 8 * 3_600
    }

    /** 由本地墙钟时刻反推纪元毫秒；测试内固定算术，不引时钟库。 */
    private fun epoch(dayIndex: Long, hour: Int, minute: Int, second: Int, offsetSec: Int): Long =
        dayIndex * DAY_MS + hour * 3_600_000L + minute * 60_000L + second * 1_000L - offsetSec * 1_000L

    private fun record(sourceId: String, bookId: String, startMs: Long, endMs: Long) =
        FoldRecord(sourceId = sourceId, bookId = bookId, startMs = startMs, endMs = endMs)

    /** 取归集成功分支；非 Folded 直接失败。 */
    private fun asFolded(outcome: DurationFolder.FoldOutcome): DurationFolder.FoldOutcome.Folded =
        when (outcome) {
            is DurationFolder.FoldOutcome.Folded -> outcome
            else -> error("期望 Folded 分支，实际：${outcome::class.simpleName}")
        }

    private fun bucketOf(buckets: List<DayBucket>, bookId: String, dayKey: String): DayBucket =
        buckets.first { it.bookId == bookId && it.dayKey == dayKey }

    @Test
    fun `空记录返回空归集表`() {
        val outcome = DurationFolder.fold(emptyList())
        assertTrue(outcome is DurationFolder.FoldOutcome.NoRecords)
    }

    @Test
    fun `同日两段时长累加进同一桶`() {
        val rec1 = record("s1", "b", epoch(0, 10, 0, 0, PLUS_EIGHT), epoch(0, 10, 30, 0, PLUS_EIGHT))
        val rec2 = record("s2", "b", epoch(0, 11, 0, 0, PLUS_EIGHT), epoch(0, 11, 30, 0, PLUS_EIGHT))
        val folded = asFolded(DurationFolder.fold(listOf(rec1, rec2), PLUS_EIGHT))
        assertEquals(1, folded.buckets.size)
        val bucket = bucketOf(folded.buckets, "b", "1970-01-01")
        assertEquals(3_600_000L, bucket.totalMs)
        assertEquals(listOf("s1", "s2"), bucket.sourceIds)
    }

    @Test
    fun `跨零点记录按本地日界切成两份`() {
        // 本地 23:30 读到次日 00:10：前 30 分钟归当日，后 10 分钟归次日。
        val rec = record(
            "s1", "b",
            epoch(0, 23, 30, 0, PLUS_EIGHT),
            epoch(1, 0, 10, 0, PLUS_EIGHT),
        )
        val folded = asFolded(DurationFolder.fold(listOf(rec), PLUS_EIGHT))
        assertEquals(2, folded.buckets.size)
        assertEquals(1_800_000L, bucketOf(folded.buckets, "b", "1970-01-01").totalMs)
        assertEquals(600_000L, bucketOf(folded.buckets, "b", "1970-01-02").totalMs)
    }

    @Test
    fun `跨两日记录首末段加中间整日三段落桶`() {
        // 本地首日 23:00 读到第三日 01:00：首日 1 小时、次日全天、第三日 1 小时。
        val rec = record(
            "s1", "b",
            epoch(0, 23, 0, 0, PLUS_EIGHT),
            epoch(2, 1, 0, 0, PLUS_EIGHT),
        )
        val folded = asFolded(DurationFolder.fold(listOf(rec), PLUS_EIGHT))
        assertEquals(3, folded.buckets.size)
        assertEquals(3_600_000L, bucketOf(folded.buckets, "b", "1970-01-01").totalMs)
        assertEquals(DAY_MS, bucketOf(folded.buckets, "b", "1970-01-02").totalMs)
        assertEquals(3_600_000L, bucketOf(folded.buckets, "b", "1970-01-03").totalMs)
    }

    @Test
    fun `负时长钳 0 留痕且不进桶`() {
        val rec = record("s1", "b", epoch(0, 10, 0, 0, 0), epoch(0, 9, 0, 0, 0))
        val folded = asFolded(DurationFolder.fold(listOf(rec)))
        assertTrue(folded.buckets.isEmpty())
        assertEquals(1, folded.traces.size)
        assertEquals(DurationFolder.REASON_NEGATIVE_DURATION, folded.traces[0].reason)
        assertEquals(0L, folded.traces[0].clampedMs)
    }

    @Test
    fun `不同书同日各自成桶`() {
        val a = record("s1", "bookA", epoch(0, 10, 0, 0, 0), epoch(0, 10, 30, 0, 0))
        val b = record("s2", "bookB", epoch(0, 10, 0, 0, 0), epoch(0, 10, 30, 0, 0))
        val folded = asFolded(DurationFolder.fold(listOf(a, b)))
        assertEquals(2, folded.buckets.size)
    }

    @Test
    fun `偏移越界钳制并留痕`() {
        val rec = record("s1", "b", epoch(0, 10, 0, 0, 0), epoch(0, 10, 30, 0, 0))
        val folded = asFolded(DurationFolder.fold(listOf(rec), offsetSeconds = 99 * 3_600))
        assertTrue(folded.traces.any { it.reason == DurationFolder.REASON_OFFSET_CLAMPED })
    }

    @Test
    fun `日键换算纪元首日为 1970-01-01`() {
        assertEquals("1970-01-01", DurationFolder.dayKeyOf(0))
        assertEquals("1970-01-02", DurationFolder.dayKeyOf(1))
    }

    @Test
    fun `同一来源重复贡献到同桶时来源 id 去重`() {
        val r1 = record("s1", "b", epoch(0, 10, 0, 0, 0), epoch(0, 10, 20, 0, 0))
        val r2 = record("s1", "b", epoch(0, 11, 0, 0, 0), epoch(0, 11, 20, 0, 0))
        val folded = asFolded(DurationFolder.fold(listOf(r1, r2)))
        assertEquals(1, folded.buckets.size)
        assertEquals(1, folded.buckets[0].sourceIds.size)
    }

    @Test
    fun `零时长记录落桶但累计为 0`() {
        val at = epoch(0, 10, 0, 0, 0)
        val rec = record("s1", "b", at, at)
        val folded = asFolded(DurationFolder.fold(listOf(rec)))
        assertEquals(1, folded.buckets.size)
        assertEquals(0L, folded.buckets[0].totalMs)
    }
}
