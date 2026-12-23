package io.legado.app.core.host.progressmerge.merge

import io.legado.app.core.host.progressmerge.record.ProgressRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * merge 子包单测：三档策略裁决、冲突阈值边界、采纳来源与逐书解释。
 * 全部用固定时刻，不读系统钟；测试框架仅 org.junit。
 */
class ProgressMergeMergeTest {

    private fun rec(
        bookId: String = "b1",
        chapter: Int = 1,
        offset: Int = 20,
        atMs: Long = 5_000L,
        deviceId: String = "dev-a",
        manualJump: Boolean = false,
    ) = ProgressRecord(bookId, chapter, offset, atMs, deviceId, manualJump)

    @Test
    fun `latest strategy picks later timestamp`() {
        val older = rec(atMs = 5_000L, deviceId = "dev-a")
        val newer = rec(atMs = 6_000L, deviceId = "dev-b")
        assertEquals(newer, MergeStrategy.LATEST.select(listOf(older, newer)))
    }

    @Test
    fun `latest strategy tie breaks by device id deterministically`() {
        val a = rec(atMs = 5_000L, deviceId = "dev-a")
        val b = rec(atMs = 5_000L, deviceId = "dev-b")
        assertEquals(a, MergeStrategy.LATEST.select(listOf(a, b)))
        assertEquals(a, MergeStrategy.LATEST.select(listOf(b, a)))
    }

    @Test
    fun `farthest strategy picks higher chapter`() {
        val low = rec(chapter = 1, offset = 90)
        val high = rec(chapter = 2, offset = 0)
        assertEquals(high, MergeStrategy.FARTHEST.select(listOf(low, high)))
    }

    @Test
    fun `farthest strategy same chapter picks higher offset`() {
        val early = rec(chapter = 1, offset = 10)
        val late = rec(chapter = 1, offset = 30)
        assertEquals(late, MergeStrategy.FARTHEST.select(listOf(early, late)))
    }

    @Test
    fun `farthest tie on position falls back to clock latest`() {
        val older = rec(chapter = 1, offset = 20, atMs = 1_000L)
        val newer = rec(chapter = 1, offset = 20, atMs = 2_000L)
        assertEquals(newer, MergeStrategy.FARTHEST.select(listOf(older, newer)))
    }

    @Test
    fun `manual first prefers manual jump even when older`() {
        val manual = rec(atMs = 1_000L, manualJump = true, deviceId = "dev-m")
        val auto = rec(atMs = 5_000L, manualJump = false, deviceId = "dev-a")
        assertEquals(manual, MergeStrategy.MANUAL_FIRST.select(listOf(auto, manual)))
    }

    @Test
    fun `manual first falls back to latest when no manual record`() {
        val autoOld = rec(atMs = 1_000L, manualJump = false)
        val autoNew = rec(atMs = 5_000L, manualJump = false)
        assertEquals(autoNew, MergeStrategy.MANUAL_FIRST.select(listOf(autoOld, autoNew)))
    }

    @Test
    fun `empty candidates resolve to null`() {
        assertNull(MergeStrategy.LATEST.select(emptyList()))
        assertNull(MergeStrategy.FARTHEST.select(emptyList()))
        assertNull(MergeStrategy.MANUAL_FIRST.select(emptyList()))
    }

    @Test
    fun `different chapter conflicts at diff one`() {
        val a = rec(chapter = 0, offset = 0)
        val b = rec(chapter = 1, offset = 0)
        val conflict = MergeConflict.between(a, b, offsetThreshold = 5)
        assertTrue(conflict.isConflict)
        assertEquals(1, conflict.chapterDiff)
        assertEquals(0, conflict.offsetDiff)
    }

    @Test
    fun `offset diff below threshold is no conflict`() {
        val a = rec(chapter = 1, offset = 10)
        val b = rec(chapter = 1, offset = 12)
        val conflict = MergeConflict.between(a, b, offsetThreshold = 5)
        assertFalse(conflict.isConflict)
        assertEquals(2, conflict.offsetDiff)
    }

    @Test
    fun `offset diff equal threshold is conflict boundary inclusive`() {
        val a = rec(chapter = 1, offset = 10)
        val b = rec(chapter = 1, offset = 15)
        val conflict = MergeConflict.between(a, b, offsetThreshold = 5)
        assertTrue(conflict.isConflict)
        assertEquals(5, conflict.offsetDiff)
    }

    @Test
    fun `merge result carries adopted source device`() {
        val adopted = rec(deviceId = "dev-x")
        val result = MergeResult.adopt(adopted, emptyList())
        assertTrue(result.hasAdoption)
        assertEquals("dev-x", result.sourceDevice)
        assertEquals("b1", result.bookId)
    }

    @Test
    fun `merge result preserves conflict list`() {
        val a = rec(chapter = 0)
        val b = rec(chapter = 2)
        val conflict = MergeConflict.between(a, b, offsetThreshold = 5)
        val result = MergeResult.adopt(b, listOf(conflict))
        assertEquals(1, result.conflicts.size)
        assertTrue(result.conflicts.single().isConflict)
    }

    @Test
    fun `explain manual adoption names device`() {
        val adopted = rec(deviceId = "dev-m", manualJump = true, atMs = 7_000L)
        val explain = MergeExplain.explain("b1", adopted, MergeStrategy.MANUAL_FIRST, emptyList())
        assertEquals("dev-m", explain.adoptedDevice)
        assertEquals(7_000L, explain.adoptedAtMs)
        assertTrue(explain.reason.contains("手动跳转"))
        assertTrue(explain.reason.contains("dev-m"))
    }

    @Test
    fun `explain null adoption gives empty reason`() {
        val explain = MergeExplain.explain("b1", null, MergeStrategy.LATEST, emptyList())
        assertNull(explain.adoptedDevice)
        assertNull(explain.adoptedAtMs)
        assertTrue(explain.reason.contains("无有效候选"))
        assertEquals(0, explain.conflictCount)
    }
}
