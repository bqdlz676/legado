package io.legado.app.ui.config.preview

import io.legado.app.core.host.audiobookmark.BookmarkMark
import io.legado.app.core.host.audiobookmark.BookmarkStage
import io.legado.app.core.host.audioresume.ResumeMark
import io.legado.app.core.host.audioresume.ResumeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 断点续播 / 书签桥单测：经 [AudioResumeBookmarkPreviewBridge] 同时对 core
 * `audioresume` 与 `audiobookmark` 两个 Host 做断言，覆盖初始空态 / 中段续听 /
 * 越界钳制 / 读完顺延 / 未载上下文 / 书签临近合并与删除 / 复位。
 * 落点与存活数按 core 口径手算得出；改坏行为即变红，不做子串放宽。
 */
class AudioResumeBookmarkPreviewBridgeTest {

    private fun bridge() = AudioResumeBookmarkPreviewBridge()

    @Test
    fun `initial snapshot both resume and bookmark empty with zero stats`() {
        val view = bridge().snapshot()
        assertFalse(view.resumeLoaded)
        assertEquals(ResumeStage.Empty, view.resumeStage)
        assertEquals(0, view.resumeStats.eventTotal)
        assertTrue(view.bookmarks.isEmpty())
        assertEquals(BookmarkStage.Empty, view.bookmarkStage)
        assertEquals(0, view.bookmarkStats.eventTotal)
    }

    @Test
    fun `resume mid chapter keeps plain in chapter point`() {
        val bridge = bridge()
        bridge.loadContext(chapterCount = 3, chapterLengthMs = 1_000L)
        bridge.resume(chapterIndex = 1, lastPositionMs = 420L, playedMs = 400L)
        val view = bridge.snapshot()
        assertEquals(1, view.resumePoint.chapterIndex)
        assertEquals(420L, view.resumePoint.offsetMs)
        assertFalse(view.resumePoint.advanced)
        assertEquals(ResumeMark.PLAIN, view.resumeMark)
        assertEquals(ResumeStage.Ready, view.resumeStage)
    }

    @Test
    fun `position beyond chapter length clamps to chapter tail`() {
        val bridge = bridge()
        bridge.loadContext(chapterCount = 3, chapterLengthMs = 1_000L)
        bridge.resume(chapterIndex = 0, lastPositionMs = 1_200L, playedMs = 900L)
        val view = bridge.snapshot()
        assertEquals(0, view.resumePoint.chapterIndex)
        assertEquals(1_000L, view.resumePoint.offsetMs)
        assertEquals(ResumeMark.CLAMPED, view.resumeMark)
        assertEquals(ResumeStage.Degraded, view.resumeStage)
        assertEquals(1, view.resumeStats.clampedCount)
    }

    @Test
    fun `chapter finished by played time advances to next chapter start`() {
        val bridge = bridge()
        bridge.loadContext(chapterCount = 3, chapterLengthMs = 1_000L)
        bridge.resume(chapterIndex = 0, lastPositionMs = 900L, playedMs = 1_000L)
        val view = bridge.snapshot()
        assertEquals(1, view.resumePoint.chapterIndex)
        assertEquals(0L, view.resumePoint.offsetMs)
        assertTrue(view.resumePoint.advanced)
        assertEquals(ResumeMark.ADVANCED, view.resumeMark)
        assertEquals(1, view.resumeStats.finishedCount)
    }

    @Test
    fun `resume before context loaded keeps empty with hint`() {
        val bridge = bridge()
        bridge.resume(chapterIndex = 0, lastPositionMs = 100L, playedMs = 0L)
        val view = bridge.snapshot()
        assertEquals(ResumeMark.EMPTY, view.resumeMark)
        assertEquals("no-context", view.resumeHint)
        assertTrue(view.resumeReason?.isNotBlank() == true)
    }

    @Test
    fun `nearby bookmarks merge keeping earlier position and removal tracks missing id`() {
        val bridge = bridge()
        bridge.loadBookmarks(
            list = AudioResumeBookmarkPreviewBridge.SampleBookmarks,
            thresholdMs = AudioResumeBookmarkPreviewBridge.SAMPLE_THRESHOLD_MS,
        )
        val merged = bridge.snapshot()
        assertEquals(2, merged.bookmarks.size)
        assertEquals(1, merged.bookmarkStats.mergedCount)
        assertEquals(BookmarkStage.Degraded, merged.bookmarkStage)
        assertEquals(30_000L, merged.bookmarks.first().positionMs)

        bridge.removeBookmark(merged.bookmarks.first().id)
        val afterRemove = bridge.snapshot()
        assertEquals(1, afterRemove.bookmarks.size)

        bridge.removeBookmark("missing-id")
        val afterMissing = bridge.snapshot()
        assertEquals(1, afterMissing.bookmarkStats.rejectedCount)
        assertEquals(BookmarkMark.INVALID, afterMissing.bookmarkMark)
    }

    @Test
    fun `reset clears both resume point and bookmark table`() {
        val bridge = bridge()
        bridge.loadContext(chapterCount = 3, chapterLengthMs = 1_000L)
        bridge.resume(chapterIndex = 0, lastPositionMs = 420L, playedMs = 400L)
        bridge.loadBookmarks(AudioResumeBookmarkPreviewBridge.SampleBookmarks, AudioResumeBookmarkPreviewBridge.SAMPLE_THRESHOLD_MS)
        bridge.reset()
        val view = bridge.snapshot()
        assertFalse(view.resumeLoaded)
        assertEquals(ResumeStage.Empty, view.resumeStage)
        assertTrue(view.bookmarks.isEmpty())
        assertEquals(BookmarkStage.Empty, view.bookmarkStage)
    }
}
