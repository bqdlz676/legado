package io.legado.app.core.host.progressrepair.repair

import io.legado.app.core.host.progressrepair.detect.AnomalyKind
import io.legado.app.core.host.progressrepair.detect.AnomalyThreshold
import io.legado.app.core.host.progressrepair.detect.ProgressSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * repair 子包单测：三档选择与保持不动、修复产出不改原记录、修复后越界自检与回落。
 * 全部用固定时刻；测试框架仅 org.junit。
 */
class ProgressRepairRepairTest {

    private fun snap(
        bookId: String = "b1",
        chapter: Int = 5,
        offset: Int = 30,
        atMs: Long = 10_000L,
        totalChapters: Int = 100,
    ) = ProgressSnapshot(bookId, chapter, offset, atMs, totalChapters)

    private val threshold = AnomalyThreshold.DEFAULT

    @Test
    fun `large chapter backward keeps old`() {
        val old = snap(chapter = 10)
        val new = snap(chapter = 2, atMs = 20_000L)
        val pick = RepairPick.pick(AnomalyKind.CHAPTER_BACKWARD, old, new, threshold)
        assertEquals(RepairOption.KEEP_OLD, pick.option)
        assertTrue(pick.decided)
        assertTrue(pick.reason.isNotBlank())
    }

    @Test
    fun `small chapter backward within lag picks middle`() {
        val old = snap(chapter = 5)
        val new = snap(chapter = 4, atMs = 20_000L)
        val pick = RepairPick.pick(AnomalyKind.CHAPTER_BACKWARD, old, new, threshold)
        assertEquals(RepairOption.MIDDLE, pick.option)
        assertTrue(pick.decided)
    }

    @Test
    fun `stalled anomaly adopts new to refresh timestamp`() {
        val old = snap()
        val new = snap(atMs = 40_000L)
        val pick = RepairPick.pick(AnomalyKind.STALLED, old, new, threshold)
        assertEquals(RepairOption.ADOPT_NEW, pick.option)
        assertTrue(pick.decided)
    }

    @Test
    fun `chapter shrink keeps old`() {
        val old = snap(totalChapters = 100)
        val new = snap(atMs = 20_000L, totalChapters = 80)
        val pick = RepairPick.pick(AnomalyKind.CHAPTER_SHRINK, old, new, threshold)
        assertEquals(RepairOption.KEEP_OLD, pick.option)
        assertTrue(pick.decided)
    }

    @Test
    fun `out of range keeps old when old is valid`() {
        val old = snap(chapter = 5)
        val new = snap(chapter = -1, atMs = 20_000L)
        val pick = RepairPick.pick(AnomalyKind.INDEX_OUT_OF_RANGE, old, new, threshold)
        assertEquals(RepairOption.KEEP_OLD, pick.option)
        assertTrue(pick.decided)
    }

    @Test
    fun `out of range with invalid old stays undecided`() {
        val old = snap(chapter = -2)
        val new = snap(chapter = -1, atMs = 20_000L)
        val pick = RepairPick.pick(AnomalyKind.INDEX_OUT_OF_RANGE, old, new, threshold)
        assertFalse(pick.decided)
        assertEquals(RepairOption.KEEP_OLD, pick.option)
        assertTrue(pick.reason.isNotBlank())
    }

    @Test
    fun `keep old apply does not mutate source and marks unchanged`() {
        val old = snap(chapter = 5, offset = 30)
        val result = RepairApply.apply(old, snap(chapter = 1, offset = 2, atMs = 20_000L), RepairOption.KEEP_OLD, maxChapter = 100)
        assertFalse(result.changed)
        assertEquals(5, result.result.chapter)
        assertEquals(30, result.result.charOffset)
        assertEquals(5, old.chapter) // 原记录未被改写
        assertEquals(30, old.charOffset)
    }

    @Test
    fun `adopt new apply carries new position`() {
        val old = snap(chapter = 5, offset = 30)
        val new = snap(chapter = 7, offset = 12, atMs = 20_000L)
        val result = RepairApply.apply(old, new, RepairOption.ADOPT_NEW, maxChapter = 100)
        assertTrue(result.changed)
        assertEquals(7, result.result.chapter)
        assertEquals(12, result.result.charOffset)
        assertEquals(RepairOption.ADOPT_NEW, result.option)
    }

    @Test
    fun `middle apply averages chapter and offset`() {
        val old = snap(chapter = 2, offset = 10)
        val new = snap(chapter = 6, offset = 30, atMs = 20_000L)
        val result = RepairApply.apply(old, new, RepairOption.MIDDLE, maxChapter = 100)
        assertEquals(4, result.result.chapter)
        assertEquals(20, result.result.charOffset)
        assertEquals(RepairOption.MIDDLE, result.option)
        assertTrue(result.changeNote.isNotBlank())
    }

    @Test
    fun `guard accepts valid snapshot and rejects negatives`() {
        assertTrue(RepairGuard.isValid(snap(chapter = 5, offset = 30), maxChapter = 100))
        assertEquals(GuardVerdict.CHAPTER_NEGATIVE, RepairGuard.check(snap(chapter = -1), maxChapter = 100))
        assertEquals(GuardVerdict.OFFSET_NEGATIVE, RepairGuard.check(snap(offset = -3), maxChapter = 100))
        assertEquals(GuardVerdict.CHAPTER_OUT_OF_RANGE, RepairGuard.check(snap(chapter = 100), maxChapter = 100))
    }

    @Test
    fun `middle candidate failing guard falls back to old`() {
        val old = snap(chapter = 0, offset = 0)
        val new = snap(chapter = 100, offset = 0, atMs = 20_000L)
        val result = RepairApply.apply(old, new, RepairOption.MIDDLE, maxChapter = 10)
        assertFalse(result.changed)
        assertEquals(RepairOption.KEEP_OLD, result.option)
        assertEquals(0, result.result.chapter)
        assertTrue(result.changeNote.contains("自检"))
    }

    @Test
    fun `adopt new on equal position only refreshes timestamp`() {
        val old = snap(chapter = 5, offset = 30, atMs = 10_000L)
        val new = snap(chapter = 5, offset = 30, atMs = 20_000L)
        val result = RepairApply.apply(old, new, RepairOption.ADOPT_NEW, maxChapter = 100)
        assertFalse(result.changed)
        assertEquals(20_000L, result.result.updatedAtMs)
    }

    @Test
    fun `middle with missing side falls back to keep old`() {
        val old = snap(chapter = 3)
        val result = RepairApply.apply(old, null, RepairOption.MIDDLE, maxChapter = 100)
        assertEquals(RepairOption.KEEP_OLD, result.option)
        assertFalse(result.changed)
        assertEquals(3, result.result.chapter)
    }
}
