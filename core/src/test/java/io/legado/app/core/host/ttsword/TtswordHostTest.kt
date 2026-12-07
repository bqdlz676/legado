package io.legado.app.core.host.ttsword

import io.legado.app.core.host.ttsword.TtswordEvent
import io.legado.app.core.host.ttsword.TtswordStage
import io.legado.app.core.host.ttsword.WordSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 句内进度纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TtswordHostTest {

    private fun host() = TtswordHost()

    private fun loadTwo(h: TtswordHost) {
        h.dispatch(
            TtswordEvent.LoadSegments(
                listOf(
                    WordSegment(0, 5, "甲"),
                    WordSegment(5, 10, "乙"),
                ),
            ),
        )
    }

    @Test
    fun `initial stage empty with no segment`() {
        val h = host()
        assertEquals(-1, h.state.currentIndex)
        assertFalse(h.state.loaded)
        assertEquals(TtswordStage.Empty, h.stage)
    }

    @Test
    fun `load segments lands ready`() {
        val h = host()
        loadTwo(h)
        assertEquals(2, h.state.segments.size)
        assertTrue(h.state.loaded)
        assertEquals(TtswordStage.Ready, h.stage)
        assertEquals(2, h.stats.segmentCount)
    }

    @Test
    fun `cursor inside first segment keeps range and progress`() {
        val h = host()
        loadTwo(h)
        h.dispatch(TtswordEvent.Move(2, 2000L))
        assertEquals(0, h.state.currentIndex)
        assertEquals(0, h.state.curStart)
        assertEquals(5, h.state.curEnd)
        assertEquals(400, h.state.progress)
        assertFalse(h.state.clamped)
        assertEquals(TtswordStage.Ready, h.stage)
    }

    @Test
    fun `progress zero at segment start`() {
        val h = host()
        loadTwo(h)
        h.dispatch(TtswordEvent.Move(0, 2001L))
        assertEquals(0, h.state.progress)
        assertEquals(0, h.state.currentIndex)
    }

    @Test
    fun `progress full at last segment end`() {
        val h = host()
        loadTwo(h)
        h.dispatch(TtswordEvent.Move(10, 2002L))
        assertEquals(1, h.state.currentIndex)
        assertEquals(1000, h.state.progress)
        assertFalse(h.state.clamped)
    }

    @Test
    fun `boundary cursor lands on next segment`() {
        val h = host()
        loadTwo(h)
        h.dispatch(TtswordEvent.Move(5, 2003L))
        assertEquals(1, h.state.currentIndex)
        assertEquals(5, h.state.curStart)
        assertEquals(10, h.state.curEnd)
        assertEquals(0, h.state.progress)
    }

    @Test
    fun `cursor inside second segment progress`() {
        val h = host()
        loadTwo(h)
        h.dispatch(TtswordEvent.Move(9, 2004L))
        assertEquals(1, h.state.currentIndex)
        assertEquals(800, h.state.progress)
    }

    @Test
    fun `negative cursor clamps to first segment`() {
        val h = host()
        loadTwo(h)
        h.dispatch(TtswordEvent.Move(-3, 2005L))
        assertEquals(0, h.state.currentIndex)
        assertEquals(0, h.state.progress)
        assertTrue(h.state.clamped)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(TtswordStage.Degraded, h.stage)
    }

    @Test
    fun `cursor beyond last clamps to last segment`() {
        val h = host()
        loadTwo(h)
        h.dispatch(TtswordEvent.Move(12, 2006L))
        assertEquals(1, h.state.currentIndex)
        assertEquals(1000, h.state.progress)
        assertTrue(h.state.clamped)
        assertEquals(TtswordStage.Degraded, h.stage)
    }

    @Test
    fun `invalid range end before start fails`() {
        val h = host()
        h.dispatch(TtswordEvent.LoadSegments(listOf(WordSegment(8, 3, "坏"))))
        assertEquals(1, h.stats.invalidCount)
        assertEquals("segment end before start", h.reason)
        assertEquals(TtswordStage.Failed, h.stage)
    }

    @Test
    fun `empty segment list lands empty`() {
        val h = host()
        h.dispatch(TtswordEvent.LoadSegments(emptyList()))
        assertEquals(0, h.state.segments.size)
        assertEquals(TtswordStage.Empty, h.stage)
    }

    @Test
    fun `move before segments loaded stays empty`() {
        val h = host()
        h.dispatch(TtswordEvent.Move(3, 2007L))
        assertEquals(-1, h.state.currentIndex)
        assertEquals("no-context", h.lastHint)
        assertEquals(TtswordStage.Empty, h.stage)
    }

    @Test
    fun `event total counts every dispatched event`() {
        val h = host()
        loadTwo(h)
        h.dispatch(TtswordEvent.Move(1, 2008L))
        h.dispatch(TtswordEvent.Move(6, 2009L))
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.finishedCount)
    }

    @Test
    fun `reset clears loaded segments`() {
        val h = host()
        loadTwo(h)
        h.dispatch(TtswordEvent.Move(2, 2010L))
        h.dispatch(TtswordEvent.Reset)
        assertFalse(h.state.loaded)
        assertEquals(0, h.state.segments.size)
        assertEquals(-1, h.state.currentIndex)
        assertEquals(TtswordStage.Empty, h.stage)
    }
}
