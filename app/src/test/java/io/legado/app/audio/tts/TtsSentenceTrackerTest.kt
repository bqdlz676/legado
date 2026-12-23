package io.legado.app.audio.tts

import io.legado.app.audio.TtsSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [TtsSentenceTracker] 句级状态机纯 JVM 验收。 */
class TtsSentenceTrackerTest {

    private fun segments(n: Int): List<TtsSegment> =
        (0 until n).map { i -> TtsSegment(index = i, charStart = i * 2, charEnd = i * 2 + 2, text = "句$i") }

    @Test
    fun `空列表不崩，当前句恒 null`() {
        val tracker = TtsSentenceTracker(emptyList())
        assertNull(tracker.current())
        assertFalse(tracker.begin(0))
        assertFalse(tracker.next())
        assertFalse(tracker.previous())
    }

    @Test
    fun `begin 合法下标进入朗读态，越界拒绝`() {
        val tracker = TtsSentenceTracker(segments(3))
        assertTrue(tracker.begin(1))
        assertEquals(1, tracker.currentIndex)
        assertEquals(TtsSentenceTracker.TrackState.SPEAKING, tracker.state)
        assertFalse(tracker.begin(-1))
        assertFalse(tracker.begin(3))
    }

    @Test
    fun `next previous 不越界`() {
        val tracker = TtsSentenceTracker(segments(3))
        tracker.begin(0)
        assertTrue(tracker.next())
        assertEquals(1, tracker.currentIndex)
        assertTrue(tracker.next())
        assertEquals(2, tracker.currentIndex)
        assertFalse(tracker.next())
        assertTrue(tracker.previous())
        assertEquals(1, tracker.currentIndex)
        assertTrue(tracker.previous())
        assertEquals(0, tracker.currentIndex)
        assertFalse(tracker.previous())
    }

    @Test
    fun `暂停与恢复状态迁移`() {
        val tracker = TtsSentenceTracker(segments(2))
        tracker.begin(0)
        assertTrue(tracker.pause())
        assertEquals(TtsSentenceTracker.TrackState.PAUSED, tracker.state)
        assertFalse(tracker.pause())
        assertTrue(tracker.resume())
        assertEquals(TtsSentenceTracker.TrackState.SPEAKING, tracker.state)
    }

    @Test
    fun `完成与复位`() {
        val tracker = TtsSentenceTracker(segments(2))
        tracker.begin(0)
        tracker.finish()
        assertEquals(TtsSentenceTracker.TrackState.FINISHED, tracker.state)
        tracker.reset()
        assertEquals(-1, tracker.currentIndex)
        assertEquals(TtsSentenceTracker.TrackState.IDLE, tracker.state)
    }

    @Test
    fun `utteranceId 编解码闭环`() {
        val id = TtsSentenceTracker.utteranceId("chapter-7", 4)
        assertEquals("aloud:chapter-7:4", id)
        val parsed = TtsSentenceTracker.parseUtteranceId(id)
        assertEquals("chapter-7" to 4, parsed)
        assertNull(TtsSentenceTracker.parseUtteranceId("other:chapter-7:4"))
        assertNull(TtsSentenceTracker.parseUtteranceId("aloud:chapter-7:x"))
        assertNull(TtsSentenceTracker.parseUtteranceId("aloud:chapter-7:-1"))
    }
}
