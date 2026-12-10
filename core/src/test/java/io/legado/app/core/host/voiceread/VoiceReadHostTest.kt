package io.legado.app.core.host.voiceread

import io.legado.app.core.host.voiceread.SpeakPhase
import io.legado.app.core.host.voiceread.VoiceEvent
import io.legado.app.core.host.voiceread.VoiceMark
import io.legado.app.core.host.voiceread.VoiceProfile
import io.legado.app.core.host.voiceread.VoiceReadHost
import io.legado.app.core.host.voiceread.VoiceStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TTS 朗读状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class VoiceReadHostTest {

    private fun host() = VoiceReadHost()

    @Test
    fun `initial idle with zero count and empty stage`() {
        val h = host()
        assertEquals(SpeakPhase.IDLE, h.state.phase)
        assertEquals(0, h.state.sentenceIndex)
        assertEquals(0, h.state.sentenceCount)
        assertEquals(0L, h.state.pendingMs)
        assertEquals(VoiceStage.Empty, h.stage)
    }

    @Test
    fun `load chapter leaves ready`() {
        val h = host()
        h.loadChapter(4)
        assertEquals(4, h.state.sentenceCount)
        assertEquals(VoiceStage.Ready, h.stage)
    }

    @Test
    fun `play valid index speaks`() {
        val h = host()
        h.loadChapter(4)
        h.dispatch(VoiceEvent.Play(2))
        assertEquals(SpeakPhase.SPEAKING, h.state.phase)
        assertEquals(2, h.state.sentenceIndex)
        assertEquals(VoiceStage.Ready, h.stage)
    }

    @Test
    fun `play negative index falls back zero and counts invalid`() {
        val h = host()
        h.loadChapter(4)
        h.dispatch(VoiceEvent.Play(-1))
        assertEquals(0, h.state.sentenceIndex)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(VoiceMark.INVALID, h.lastMark)
        assertEquals(VoiceStage.Degraded, h.stage)
    }

    @Test
    fun `play index beyond count falls back zero and counts invalid`() {
        val h = host()
        h.loadChapter(4)
        h.dispatch(VoiceEvent.Play(4))
        assertEquals(0, h.state.sentenceIndex)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(VoiceMark.INVALID, h.lastMark)
    }

    @Test
    fun `profile out of bounds clamped and counts clamped`() {
        val h = host()
        h.dispatch(VoiceEvent.SetProfile(VoiceProfile(3.0f, 0.1f, "vox")))
        assertEquals(2.0f, h.state.profile.speechRate, 0.0001f)
        assertEquals(0.5f, h.state.profile.pitch, 0.0001f)
        assertEquals("vox", h.state.profile.voiceId)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(VoiceMark.CLAMPED, h.lastMark)
        assertEquals(VoiceStage.Degraded, h.stage)
    }

    @Test
    fun `profile in bounds kept plain`() {
        val h = host()
        h.dispatch(VoiceEvent.SetProfile(VoiceProfile(1.2f, 0.9f, "vox-b")))
        assertEquals(1.2f, h.state.profile.speechRate, 0.0001f)
        assertEquals(0.9f, h.state.profile.pitch, 0.0001f)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(VoiceMark.PLAIN, h.lastMark)
    }

    @Test
    fun `sentence done advances index`() {
        val h = host()
        h.loadChapter(4)
        h.dispatch(VoiceEvent.Play(0))
        h.dispatch(VoiceEvent.SentenceDone)
        assertEquals(1, h.state.sentenceIndex)
        assertEquals(SpeakPhase.SPEAKING, h.state.phase)
    }

    @Test
    fun `done at last sentence goes idle and counts finished`() {
        val h = host()
        h.loadChapter(2)
        h.dispatch(VoiceEvent.Play(1))
        h.dispatch(VoiceEvent.SentenceDone)
        assertEquals(2, h.state.sentenceIndex)
        assertEquals(SpeakPhase.IDLE, h.state.phase)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(VoiceMark.FINISHED, h.lastMark)
    }

    @Test
    fun `done while paused rejected and state unchanged`() {
        val h = host()
        h.loadChapter(3)
        h.dispatch(VoiceEvent.Play(0))
        h.dispatch(VoiceEvent.Pause)
        h.dispatch(VoiceEvent.SentenceDone)
        assertEquals(0, h.state.sentenceIndex)
        assertEquals(SpeakPhase.PAUSED, h.state.phase)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(VoiceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `buffer keeps longest wait only`() {
        val h = host()
        h.loadChapter(3)
        h.dispatch(VoiceEvent.Play(0))
        h.dispatch(VoiceEvent.Buffer(120L))
        h.dispatch(VoiceEvent.Buffer(60L))
        assertEquals(SpeakPhase.BUFFERING, h.state.phase)
        assertEquals(120L, h.state.pendingMs)
    }

    @Test
    fun `resume from buffer clears wait and counts buffered`() {
        val h = host()
        h.loadChapter(3)
        h.dispatch(VoiceEvent.Play(0))
        h.dispatch(VoiceEvent.Buffer(120L))
        h.dispatch(VoiceEvent.Resume)
        assertEquals(SpeakPhase.SPEAKING, h.state.phase)
        assertEquals(0L, h.state.pendingMs)
        assertEquals(1, h.stats.bufferedCount)
        assertEquals(VoiceMark.BUFFERED, h.lastMark)
    }

    @Test
    fun `resume from paused speaks without buffered count`() {
        val h = host()
        h.loadChapter(3)
        h.dispatch(VoiceEvent.Play(0))
        h.dispatch(VoiceEvent.Pause)
        h.dispatch(VoiceEvent.Resume)
        assertEquals(SpeakPhase.SPEAKING, h.state.phase)
        assertEquals(0, h.stats.bufferedCount)
    }

    @Test
    fun `fail lands failed stage with reason`() {
        val h = host()
        h.dispatch(VoiceEvent.Fail("tts-engine-missing"))
        assertEquals(SpeakPhase.FAILED, h.state.phase)
        assertEquals(VoiceStage.Failed, h.stage)
        assertEquals("tts-engine-missing", h.reason)
    }

    @Test
    fun `negative chapter count invalid and stays empty`() {
        val h = host()
        h.loadChapter(-3)
        assertEquals(0, h.state.sentenceCount)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(VoiceStage.Empty, h.stage)
    }

    @Test
    fun `reset restores defaults`() {
        val h = host()
        h.loadChapter(3)
        h.dispatch(VoiceEvent.Play(0))
        h.dispatch(VoiceEvent.Buffer(80L))
        h.dispatch(VoiceEvent.Reset)
        assertEquals(SpeakPhase.IDLE, h.state.phase)
        assertEquals(0, h.state.sentenceIndex)
        assertEquals(0, h.state.sentenceCount)
        assertEquals(0L, h.state.pendingMs)
        assertEquals(VoiceStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero evicted and overwrite`() {
        val h = host()
        h.loadChapter(3)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["evictedCount"])
        assertEquals(0, snap["overwriteCount"])
        assertFalse(h.stats.snapshot().containsKey("hitCount"))
        assertTrue(h.stats.snapshot().containsKey("bufferedCount"))
    }

    @Test
    fun `reset retains rejected buffered counters`() {
        val h = host()
        h.loadChapter(3)
        h.dispatch(VoiceEvent.Play(0))
        h.dispatch(VoiceEvent.Buffer(80L))
        h.dispatch(VoiceEvent.Pause)
        h.dispatch(VoiceEvent.SentenceDone)
        h.dispatch(VoiceEvent.Reset)
        assertEquals(VoiceStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(6, h.stats.eventTotal)
    }

    @Test
    fun `failed stage sticky after later play`() {
        val h = host()
        h.loadChapter(3)
        h.dispatch(VoiceEvent.Fail("tts-engine-missing"))
        h.dispatch(VoiceEvent.Play(0))
        assertEquals(VoiceStage.Failed, h.stage)
        assertEquals("tts-engine-missing", h.reason)
    }

    @Test
    fun `mixed batch tally matches events`() {
        val h = host()
        h.loadChapter(4)
        h.dispatch(VoiceEvent.Play(2))
        h.dispatch(VoiceEvent.Play(-1))
        h.dispatch(VoiceEvent.SetProfile(VoiceProfile(3.0f, 0.1f, "vox")))
        h.dispatch(VoiceEvent.Buffer(120L))
        h.dispatch(VoiceEvent.Resume)
        assertEquals(6, h.stats.eventTotal)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.bufferedCount)
    }

    @Test
    fun `negative chapter count then play still invalid`() {
        val h = host()
        h.loadChapter(-3)
        h.dispatch(VoiceEvent.Play(0))
        assertEquals(2, h.stats.invalidCount)
        assertEquals(0, h.state.sentenceIndex)
    }
}
