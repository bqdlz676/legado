package io.legado.app.core.sessionrestore

import io.legado.app.core.sessionrestore.restore.RestoreFallback
import io.legado.app.core.sessionrestore.restore.RestoreGuard
import io.legado.app.core.sessionrestore.restore.RestorePlanner
import io.legado.app.core.sessionrestore.restore.RestoreTarget
import io.legado.app.core.sessionrestore.state.ReadingSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 恢复计划测试：章节回退、偏移夹取、原因三态、守卫判定与 FRESH 兜底全覆盖
class RestorePlannerTest {

    private fun session(chapter: Int, offset: Int, dev: String = "d") =
        ReadingSession("b", chapter, offset, 0, 1000L, dev)

    @Test
    fun planOkReason() {
        val sizes = mapOf(0 to 500, 1 to 300, 2 to 400)
        val t = RestorePlanner.plan(session(1, 120), sizes, 2)
        assertEquals(1, t.chapterIndex)
        assertEquals(120, t.offsetInChapter)
        assertEquals("OK", t.reason)
    }

    @Test
    fun planChapterMissingNearestLower() {
        val sizes = mapOf(0 to 500, 1 to 300, 3 to 400)
        val t = RestorePlanner.plan(session(2, 50), sizes, 3)
        assertEquals(1, t.chapterIndex)
        assertEquals("CHAPTER_MISSING", t.reason)
    }

    @Test
    fun planNoCandidateFallsToZero() {
        val sizes = mapOf(2 to 400, 3 to 400)
        val t = RestorePlanner.plan(session(1, 50), sizes, 3)
        assertEquals(0, t.chapterIndex)
        assertEquals("CHAPTER_MISSING", t.reason)
    }

    @Test
    fun planOffsetClampedToChapterEnd() {
        val sizes = mapOf(0 to 500, 1 to 300)
        val t = RestorePlanner.plan(session(1, 900), sizes, 1)
        assertEquals(1, t.chapterIndex)
        assertEquals(300, t.offsetInChapter)
        assertEquals("OFFSET_CLAMPED", t.reason)
    }

    @Test
    fun planEmptySizesFallbackZero() {
        val t = RestorePlanner.plan(session(4, 900), emptyMap(), 4)
        assertEquals(0, t.chapterIndex)
        assertEquals(0, t.offsetInChapter)
        assertEquals("CHAPTER_MISSING", t.reason)
    }

    @Test
    fun guardValid() {
        val t = RestoreTarget(2, 10, "OK")
        assertTrue(RestoreGuard.valid(t, 5))
    }

    @Test
    fun guardRejectsOverMaxChapter() {
        val t = RestoreTarget(7, 10, "OK")
        assertFalse(RestoreGuard.valid(t, 5))
    }

    @Test
    fun guardRejectsNegativeOffset() {
        val t = RestoreTarget(2, -1, "OK")
        assertFalse(RestoreGuard.valid(t, 5))
    }

    @Test
    fun fallbackFresh() {
        val t = RestoreFallback.first()
        assertEquals(0, t.chapterIndex)
        assertEquals(0, t.offsetInChapter)
        assertEquals("FRESH", t.reason)
    }
}
