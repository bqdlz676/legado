package io.legado.app.core.host.ttsseek

import io.legado.app.core.host.ttsseek.SeekRange
import io.legado.app.core.host.ttsseek.TtsseekEvent
import io.legado.app.core.host.ttsseek.TtsseekStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 点按跳转纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TtsseekHostTest {

    private fun host() = TtsseekHost()

    private fun loadThree(h: TtsseekHost) {
        h.dispatch(
            TtsseekEvent.LoadRanges(
                listOf(
                    SeekRange(0, 0, 0, 5),
                    SeekRange(0, 1, 5, 10),
                    SeekRange(1, 0, 10, 16),
                ),
            ),
        )
    }

    @Test
    fun `initial target empty with no range`() {
        val h = host()
        assertEquals(-1, h.state.target.paraIndex)
        assertEquals(-1, h.state.target.sentenceIndex)
        assertFalse(h.state.loaded)
        assertEquals(TtsseekStage.Empty, h.stage)
    }

    @Test
    fun `load ranges lands ready`() {
        val h = host()
        loadThree(h)
        assertEquals(3, h.state.ranges.size)
        assertTrue(h.state.loaded)
        assertEquals(TtsseekStage.Ready, h.stage)
        assertEquals(3, h.stats.rangeCount)
    }

    @Test
    fun `tap inside second range keeps para and sentence`() {
        val h = host()
        loadThree(h)
        h.dispatch(TtsseekEvent.Seek(7, 3000L))
        assertEquals(0, h.state.target.paraIndex)
        assertEquals(1, h.state.target.sentenceIndex)
        assertEquals(5, h.state.target.start)
        assertEquals(10, h.state.target.end)
        assertEquals(7, h.state.target.landedOffset)
        assertFalse(h.state.target.fallback)
        assertEquals(TtsseekStage.Ready, h.stage)
    }

    @Test
    fun `tap at range start hits that range`() {
        val h = host()
        loadThree(h)
        h.dispatch(TtsseekEvent.Seek(0, 3001L))
        assertEquals(0, h.state.target.paraIndex)
        assertEquals(0, h.state.target.sentenceIndex)
        assertEquals(0, h.state.target.landedOffset)
    }

    @Test
    fun `boundary offset lands on next range`() {
        val h = host()
        loadThree(h)
        h.dispatch(TtsseekEvent.Seek(5, 3002L))
        assertEquals(0, h.state.target.paraIndex)
        assertEquals(1, h.state.target.sentenceIndex)
        assertEquals(5, h.state.target.landedOffset)
        assertFalse(h.state.target.fallback)
    }

    @Test
    fun `tap inside third range crosses paragraph`() {
        val h = host()
        loadThree(h)
        h.dispatch(TtsseekEvent.Seek(12, 3003L))
        assertEquals(1, h.state.target.paraIndex)
        assertEquals(0, h.state.target.sentenceIndex)
        assertEquals(12, h.state.target.landedOffset)
    }

    @Test
    fun `negative offset falls back to first range start`() {
        val h = host()
        loadThree(h)
        h.dispatch(TtsseekEvent.Seek(-4, 3004L))
        assertEquals(0, h.state.target.paraIndex)
        assertEquals(0, h.state.target.sentenceIndex)
        assertEquals(0, h.state.target.landedOffset)
        assertTrue(h.state.target.fallback)
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(TtsseekStage.Degraded, h.stage)
    }

    @Test
    fun `offset beyond last falls back to last range end`() {
        val h = host()
        loadThree(h)
        h.dispatch(TtsseekEvent.Seek(20, 3005L))
        assertEquals(1, h.state.target.paraIndex)
        assertEquals(0, h.state.target.sentenceIndex)
        assertEquals(16, h.state.target.landedOffset)
        assertTrue(h.state.target.fallback)
        assertEquals(TtsseekStage.Degraded, h.stage)
    }

    @Test
    fun `offset equal to last end stays last without fallback`() {
        val h = host()
        loadThree(h)
        h.dispatch(TtsseekEvent.Seek(16, 3006L))
        assertEquals(16, h.state.target.landedOffset)
        assertFalse(h.state.target.fallback)
    }

    @Test
    fun `invalid range end before start fails`() {
        val h = host()
        h.dispatch(TtsseekEvent.LoadRanges(listOf(SeekRange(0, 0, 9, 3))))
        assertEquals(1, h.stats.invalidCount)
        assertEquals("seek range invalid", h.reason)
        assertEquals(TtsseekStage.Failed, h.stage)
    }

    @Test
    fun `negative index fails`() {
        val h = host()
        h.dispatch(TtsseekEvent.LoadRanges(listOf(SeekRange(-1, 0, 0, 4))))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(TtsseekStage.Failed, h.stage)
    }

    @Test
    fun `empty range list lands empty`() {
        val h = host()
        h.dispatch(TtsseekEvent.LoadRanges(emptyList()))
        assertEquals(0, h.state.ranges.size)
        assertEquals(TtsseekStage.Empty, h.stage)
    }

    @Test
    fun `seek before ranges loaded stays empty`() {
        val h = host()
        h.dispatch(TtsseekEvent.Seek(3, 3007L))
        assertEquals(-1, h.state.target.paraIndex)
        assertEquals("no-context", h.lastHint)
        assertEquals(TtsseekStage.Empty, h.stage)
    }

    @Test
    fun `event total counts every dispatched event`() {
        val h = host()
        loadThree(h)
        h.dispatch(TtsseekEvent.Seek(2, 3008L))
        h.dispatch(TtsseekEvent.Seek(11, 3009L))
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.finishedCount)
    }

    @Test
    fun `reset clears loaded ranges and target`() {
        val h = host()
        loadThree(h)
        h.dispatch(TtsseekEvent.Seek(3, 3010L))
        h.dispatch(TtsseekEvent.Reset)
        assertFalse(h.state.loaded)
        assertEquals(0, h.state.ranges.size)
        assertEquals(-1, h.state.target.paraIndex)
        assertEquals(TtsseekStage.Empty, h.stage)
    }
}
