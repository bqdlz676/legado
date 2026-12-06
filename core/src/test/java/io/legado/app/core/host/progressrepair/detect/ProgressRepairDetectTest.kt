package io.legado.app.core.host.progressrepair.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * detect 子包单测：四类异常各一例、阈值等号边界、负数钳 0、留痕计数与跳过原因。
 * 全部用固定时刻，不读系统钟；测试框架仅 org.junit。
 */
class ProgressRepairDetectTest {

    private fun snap(
        bookId: String = "b1",
        chapter: Int = 5,
        offset: Int = 30,
        atMs: Long = 10_000L,
        totalChapters: Int = 100,
    ) = ProgressSnapshot(bookId, chapter, offset, atMs, totalChapters)

    private val threshold = AnomalyThreshold.DEFAULT

    @Test
    fun `chapter backward hit carries old and new chapter evidence`() {
        val old = snap(chapter = 5, offset = 30)
        val new = snap(chapter = 3, offset = 10, atMs = 20_000L)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = 30_000L)
        val hit = result.hits.single { it.kind == AnomalyKind.CHAPTER_BACKWARD }
        assertEquals(5, hit.oldChapter)
        assertEquals(3, hit.newChapter)
        assertEquals("b1", hit.bookId)
        assertTrue(hit.detail.contains("退至 3"))
        assertEquals(1, result.trace.hitCount)
    }

    @Test
    fun `offset regress equal lag threshold is backward boundary inclusive`() {
        val old = snap(chapter = 5, offset = 30)
        val new = snap(chapter = 5, offset = 25, atMs = 20_000L)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = 30_000L)
        assertTrue(result.hits.any { it.kind == AnomalyKind.CHAPTER_BACKWARD })
    }

    @Test
    fun `offset regress below threshold is not backward`() {
        val old = snap(chapter = 5, offset = 30)
        val new = snap(chapter = 5, offset = 28, atMs = 20_000L)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = 30_000L)
        assertFalse(result.hits.any { it.kind == AnomalyKind.CHAPTER_BACKWARD })
    }

    @Test
    fun `negative chapter is out of range`() {
        val old = snap(chapter = 2)
        val new = snap(chapter = -1, offset = 0, atMs = 20_000L)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = 30_000L)
        val hit = result.hits.single { it.kind == AnomalyKind.INDEX_OUT_OF_RANGE }
        assertTrue(hit.detail.contains("章序为负"))
    }

    @Test
    fun `chapter at total count is out of range but last valid chapter is not`() {
        val old = snap(chapter = 9, totalChapters = 10)
        val over = snap(chapter = 10, offset = 0, atMs = 20_000L, totalChapters = 10)
        val overResult = AnomalyScan.scan(old, over, threshold, nowMs = 30_000L)
        assertTrue(overResult.hits.any { it.kind == AnomalyKind.INDEX_OUT_OF_RANGE })

        val last = snap(chapter = 9, offset = 0, atMs = 20_000L, totalChapters = 10)
        val lastResult = AnomalyScan.scan(old, last, threshold, nowMs = 30_000L)
        assertFalse(lastResult.hits.any { it.kind == AnomalyKind.INDEX_OUT_OF_RANGE })
    }

    @Test
    fun `stall at equal window is stalled boundary inclusive`() {
        val old = snap(chapter = 5, offset = 30, atMs = 0L)
        val new = snap(chapter = 5, offset = 30, atMs = threshold.stallWindowMs)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = threshold.stallWindowMs + 1_000L)
        val hit = result.hits.single { it.kind == AnomalyKind.STALLED }
        assertEquals(threshold.stallWindowMs, hit.elapsedMs)
    }

    @Test
    fun `stall below window with same position is not stalled`() {
        val old = snap(chapter = 5, offset = 30, atMs = 0L)
        val new = snap(chapter = 5, offset = 30, atMs = threshold.stallWindowMs - 1L)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = threshold.stallWindowMs + 1_000L)
        assertFalse(result.hits.any { it.kind == AnomalyKind.STALLED })
    }

    @Test
    fun `shrunk total chapter count is chapter shrink`() {
        val old = snap(totalChapters = 100)
        val new = snap(atMs = 20_000L, totalChapters = 80)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = 30_000L)
        val hit = result.hits.single { it.kind == AnomalyKind.CHAPTER_SHRINK }
        assertEquals(100, hit.oldTotalChapters)
        assertEquals(80, hit.newTotalChapters)
    }

    @Test
    fun `healthy forward progress produces no hits`() {
        val old = snap(chapter = 5, offset = 30, atMs = 10_000L)
        val new = snap(chapter = 6, offset = 12, atMs = 20_000L)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = 30_000L)
        assertTrue(result.hits.isEmpty())
        assertEquals(0, result.trace.hitCount)
        assertEquals(1, result.trace.checkedCount)
    }

    @Test
    fun `negative thresholds clamp to zero`() {
        val t = AnomalyThreshold.of(regressChapterLag = -3, regressOffsetLag = -1, stallWindowMs = -5L)
        assertEquals(0, t.regressChapterLag)
        assertEquals(0, t.regressOffsetLag)
        assertEquals(0L, t.stallWindowMs)
    }

    @Test
    fun `missing previous snapshot is skipped with reason`() {
        val result = AnomalyScan.scan(null, snap(), threshold, nowMs = 30_000L)
        assertTrue(result.hits.isEmpty())
        assertEquals("缺旧快照", result.trace.skippedReasons.single())
    }

    @Test
    fun `blank book id is skipped with reason`() {
        val old = snap(bookId = "   ")
        val new = snap(atMs = 20_000L)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = 30_000L)
        assertTrue(result.trace.skippedReasons.single().contains("空白"))
    }

    @Test
    fun `mismatched book ids are skipped with reason`() {
        val old = snap(bookId = "b1")
        val new = snap(bookId = "b2", atMs = 20_000L)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = 30_000L)
        assertTrue(result.trace.skippedReasons.single().contains("非同书"))
    }

    @Test
    fun `future stamped snapshot is skipped with reason`() {
        val old = snap(atMs = 10_000L)
        val new = snap(atMs = nowMs0 + 6L * 60L * 1000L)
        val result = AnomalyScan.scan(old, new, threshold, nowMs = nowMs0)
        assertTrue(result.trace.skippedReasons.single().contains("超前"))
    }

    @Test
    fun `same position comparison ignores timestamp`() {
        val a = snap(atMs = 10_000L)
        val b = snap(atMs = 20_000L)
        assertTrue(a.samePositionAs(b))
        assertFalse(a.samePositionAs(snap(chapter = 6)))
    }

    private companion object {
        const val nowMs0 = 30_000L
    }
}
