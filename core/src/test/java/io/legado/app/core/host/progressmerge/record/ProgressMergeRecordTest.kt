package io.legado.app.core.host.progressmerge.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * record 子包单测：时钟确定性定序、批次聚合、过滤剔除与留痕。
 * 全部用固定 nowMs，不读系统钟；测试框架仅 org.junit。
 */
class ProgressMergeRecordTest {

    private val nowMs: Long = 10_000L
    private val retentionMs: Long = 1_000L

    private fun rec(
        bookId: String = "b1",
        chapter: Int = 1,
        offset: Int = 20,
        atMs: Long = 5_000L,
        deviceId: String = "dev-a",
        manualJump: Boolean = false,
    ) = ProgressRecord(bookId, chapter, offset, atMs, deviceId, manualJump)

    @Test
    fun `later timestamp ranks after earlier`() {
        val earlier = rec(atMs = 5_000L)
        val later = rec(atMs = 6_000L)
        assertTrue(RecordClock.isAfter(later, earlier))
        assertFalse(RecordClock.isAfter(earlier, later))
    }

    @Test
    fun `earlier timestamp ranks before later`() {
        val earlier = rec(atMs = 5_000L)
        val later = rec(atMs = 6_000L)
        assertTrue(RecordClock.isBefore(earlier, later))
    }

    @Test
    fun `same timestamp breaks tie by device id ascending`() {
        val a = rec(atMs = 5_000L, deviceId = "dev-a")
        val b = rec(atMs = 5_000L, deviceId = "dev-b")
        assertTrue(RecordClock.compare(a, b) < 0)
        assertTrue(RecordClock.compare(b, a) > 0)
    }

    @Test
    fun `comparison order is deterministic across repeats`() {
        val a = rec(atMs = 5_000L, deviceId = "dev-a")
        val b = rec(atMs = 5_000L, deviceId = "dev-b")
        assertEquals(RecordClock.compare(a, b), RecordClock.compare(a, b))
        assertEquals(RecordClock.compare(b, a), -RecordClock.compare(a, b))
    }

    @Test
    fun `latestOf picks later record`() {
        val earlier = rec(atMs = 5_000L)
        val later = rec(atMs = 6_000L)
        assertEquals(later, RecordClock.latestOf(earlier, later))
        assertEquals(later, RecordClock.latestOf(later, earlier))
    }

    @Test
    fun `latestOf tie picks smaller device id`() {
        val a = rec(atMs = 5_000L, deviceId = "dev-a")
        val b = rec(atMs = 5_000L, deviceId = "dev-b")
        assertEquals(a, RecordClock.latestOf(a, b))
    }

    @Test
    fun `bundle filters records by book and exposes version`() {
        val bundle = RecordBundle(
            deviceId = "dev-a",
            version = 7L,
            records = listOf(rec(bookId = "b1"), rec(bookId = "b2")),
        )
        assertEquals(7L, bundle.version)
        assertEquals("dev-a", bundle.deviceId)
        assertEquals(1, bundle.recordsFor("b1").size)
        assertEquals(0, bundle.recordsFor("ghost").size)
        assertFalse(bundle.isEmpty())
    }

    @Test
    fun `filter keeps legal record`() {
        // 默认 5_000 早于保留窗口边界 9_000，会按过期剔除；本用例只验合法性，记录取在窗口内。
        val result = RecordFilter().filter(listOf(rec(atMs = nowMs)), nowMs, retentionMs)
        assertEquals(1, result.keptCount)
        assertEquals(0, result.droppedCount)
    }

    @Test
    fun `blank book id dropped as blank book`() {
        val result = RecordFilter().filter(
            listOf(rec(bookId = "   "), rec(bookId = "")),
            nowMs,
            retentionMs,
        )
        assertEquals(0, result.keptCount)
        assertEquals(2, result.droppedCount)
        assertEquals(FilterReason.BlankBook, result.dropped.first().reason)
    }

    @Test
    fun `blank device id dropped as blank device`() {
        val result = RecordFilter().filter(listOf(rec(deviceId = "  ")), nowMs, retentionMs)
        assertEquals(FilterReason.BlankDevice, result.dropped.single().reason)
    }

    @Test
    fun `negative chapter and offset dropped`() {
        val result = RecordFilter().filter(
            listOf(rec(chapter = -1), rec(offset = -1)),
            nowMs,
            retentionMs,
        )
        assertEquals(FilterReason.NegativeChapter, result.dropped[0].reason)
        assertEquals(FilterReason.NegativeOffset, result.dropped[1].reason)
    }

    @Test
    fun `future stamped beyond tolerance dropped`() {
        val future = nowMs + RecordFilter.FUTURE_TOLERANCE_MS + 1L
        val result = RecordFilter().filter(listOf(rec(atMs = future)), nowMs, retentionMs)
        assertEquals(FilterReason.FutureStamped, result.dropped.single().reason)
    }

    @Test
    fun `record at tolerance boundary kept`() {
        val boundary = nowMs + RecordFilter.FUTURE_TOLERANCE_MS
        val result = RecordFilter().filter(listOf(rec(atMs = boundary)), nowMs, retentionMs)
        assertEquals(1, result.keptCount)
    }

    @Test
    fun `stale older than retention dropped expired`() {
        val old = nowMs - retentionMs - 1L
        val result = RecordFilter().filter(listOf(rec(atMs = old)), nowMs, retentionMs)
        assertEquals(FilterReason.Expired, result.dropped.single().reason)
    }

    @Test
    fun `retention disabled keeps old record`() {
        val old = nowMs - retentionMs - 1L
        val result = RecordFilter().filter(listOf(rec(atMs = old)), nowMs, retentionMs = 0L)
        assertEquals(1, result.keptCount)
    }

    @Test
    fun `expiry boundary record exactly at horizon kept`() {
        val boundary = nowMs - retentionMs
        val result = RecordFilter().filter(listOf(rec(atMs = boundary)), nowMs, retentionMs)
        assertEquals(1, result.keptCount)
    }

    @Test
    fun `dropped entry keeps record and reason trace`() {
        val bad = rec(bookId = "", chapter = -3, offset = -5)
        val result = RecordFilter().filter(listOf(bad), nowMs, retentionMs)
        val trace = result.dropped.single()
        assertEquals(bad, trace.record)
        assertEquals(FilterReason.BlankBook, trace.reason)
    }

    @Test
    fun `keptFor returns book subset`() {
        val result = RecordFilter().filter(
            listOf(rec(bookId = "b1", atMs = nowMs), rec(bookId = "b2", atMs = nowMs)),
            nowMs,
            retentionMs,
        )
        assertEquals(1, result.keptFor("b2").size)
        assertTrue(result.keptFor("ghost").isEmpty())
    }
}
