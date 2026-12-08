package io.legado.app.core.host.audiochapter

import io.legado.app.core.host.audiochapter.ChapterEvent
import io.legado.app.core.host.audiochapter.ChapterMark
import io.legado.app.core.host.audiochapter.ChapterStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节切分纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class AudiochapterHostTest {

    private fun host() = AudiochapterHost()

    @Test
    fun `initial state empty with no spans`() {
        val h = host()
        assertTrue(h.state.spans.isEmpty())
        assertEquals(ChapterStage.Empty, h.stage)
    }

    @Test
    fun `even split divides total evenly across chapters`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 4))
        assertEquals(4, h.state.spans.size)
        val first = h.state.spans.first()
        assertEquals(0L, first.startMs)
        assertEquals(250L, first.endMs)
        assertEquals(250L, first.lengthMs)
        assertEquals(ChapterMark.EVEN, h.lastMark)
        assertEquals(ChapterStage.Ready, h.stage)
    }

    @Test
    fun `remainder one millisecond goes to first chapters`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 3))
        assertEquals(334L, h.state.spans[0].lengthMs)
        assertEquals(333L, h.state.spans[1].lengthMs)
        assertEquals(333L, h.state.spans[2].lengthMs)
        assertEquals(ChapterMark.REMAINDER, h.lastMark)
        assertEquals(ChapterStage.Degraded, h.stage)
    }

    @Test
    fun `last span end equals total duration`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 3))
        assertEquals(1000L, h.state.spans.last().endMs)
    }

    @Test
    fun `adjacent chapters connect start to previous end`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 4))
        for (i in 1 until h.state.spans.size) {
            assertEquals(h.state.spans[i - 1].endMs, h.state.spans[i].startMs)
        }
    }

    @Test
    fun `single chapter spans whole total`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 500L, chapterCount = 1))
        assertEquals(1, h.state.spans.size)
        assertEquals(0L, h.state.spans.first().startMs)
        assertEquals(500L, h.state.spans.first().endMs)
    }

    @Test
    fun `zero total yields zero length spans`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 0L, chapterCount = 3))
        assertEquals(3, h.state.spans.size)
        assertTrue(h.state.spans.all { it.lengthMs == 0L })
    }

    @Test
    fun `zero chapter count fails and counts invalid`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ChapterMark.INVALID, h.lastMark)
        assertEquals(ChapterStage.Failed, h.stage)
    }

    @Test
    fun `negative total fails and counts invalid`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = -1L, chapterCount = 2))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ChapterStage.Failed, h.stage)
    }

    @Test
    fun `reset clears spans and restores empty`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 4))
        h.dispatch(ChapterEvent.Reset)
        assertTrue(h.state.spans.isEmpty())
        assertEquals(ChapterStage.Empty, h.stage)
    }

    @Test
    fun `chapter lengths sum back to total`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 3))
        val sum = h.state.spans.sumOf { it.lengthMs }
        assertEquals(1000L, sum)
    }

    @Test
    fun `snapshot exposes even and remainder counts`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["remainderCount"])
        assertEquals(0, snap["evenCount"])
    }

    @Test
    fun `failed split carries reason and hint`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 0))
        assertEquals("total duration non-negative and chapter count positive", h.reason)
        assertEquals("invalid-split", h.lastHint)
    }

    @Test
    fun `failed stage is not overwritten by later valid split`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 0))
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 4))
        assertEquals(ChapterStage.Failed, h.stage)
        assertEquals("total duration non-negative and chapter count positive", h.reason)
    }

    @Test
    fun `snapshot records event total survivors and zero placeholder`() {
        val h = host()
        h.dispatch(ChapterEvent.Split(totalMs = 1000L, chapterCount = 4))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(4, snap["survivorsCount"])
        assertEquals(1, snap["evenCount"])
        assertEquals(0, snap["remainderCount"])
        assertEquals(0, snap["placeholderCount"])
    }
}
