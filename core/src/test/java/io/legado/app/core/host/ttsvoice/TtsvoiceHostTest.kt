package io.legado.app.core.host.ttsvoice

import io.legado.app.core.host.ttsvoice.VoiceCandidate
import io.legado.app.core.host.ttsvoice.VoiceEvent
import io.legado.app.core.host.ttsvoice.VoiceMark
import io.legado.app.core.host.ttsvoice.VoiceStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 音色匹配纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TtsvoiceHostTest {

    private fun host() = TtsvoiceHost()

    private fun candidate(id: String, language: String, gender: String, label: String) =
        VoiceCandidate(voiceId = id, language = language, gender = gender, label = label)

    private fun loadSample(h: TtsvoiceHost) {
        h.dispatch(
            VoiceEvent.LoadCandidates(
                listOf(
                    candidate("zh-male", "zh", "male", "中文男声"),
                    candidate("zh-female", "zh", "female", "中文女声"),
                    candidate("en-male", "en", "male", "英文男声"),
                ),
            ),
        )
    }

    @Test
    fun `initial stage empty with no chosen voice`() {
        val h = host()
        assertEquals(0, h.state.candidates.size)
        assertNull(h.state.chosen)
        assertEquals(VoiceStage.Empty, h.stage)
    }

    @Test
    fun `load candidates keeps chosen null until match`() {
        val h = host()
        loadSample(h)
        assertEquals(3, h.state.candidates.size)
        assertNull(h.state.chosen)
    }

    @Test
    fun `exact language and gender matches plain voice`() {
        val h = host()
        loadSample(h)
        h.dispatch(VoiceEvent.Match("zh", "male", 3000L))
        assertEquals("zh-male", h.state.chosen?.voiceId)
        assertFalse(h.state.chosen?.fallback!!)
        assertEquals(VoiceMark.PLAIN, h.lastMark)
        assertEquals(VoiceStage.Ready, h.stage)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `exact match for second female voice`() {
        val h = host()
        loadSample(h)
        h.dispatch(VoiceEvent.Match("zh", "female", 3001L))
        assertEquals("zh-female", h.state.chosen?.voiceId)
        assertFalse(h.state.chosen?.fallback!!)
    }

    @Test
    fun `language only match falls back to first voice of that language`() {
        val h = host()
        loadSample(h)
        h.dispatch(VoiceEvent.Match("zh", "neutral", 3002L))
        assertEquals("zh-male", h.state.chosen?.voiceId)
        assertTrue(h.state.chosen?.fallback!!)
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(VoiceMark.FALLBACK, h.lastMark)
        assertEquals(VoiceStage.Degraded, h.stage)
    }

    @Test
    fun `unknown language falls back to first candidate`() {
        val h = host()
        loadSample(h)
        h.dispatch(VoiceEvent.Match("fr", "male", 3003L))
        assertEquals("zh-male", h.state.chosen?.voiceId)
        assertTrue(h.state.chosen?.fallback!!)
        assertEquals(VoiceMark.FALLBACK, h.lastMark)
    }

    @Test
    fun `unknown gender on known language still matches language candidate`() {
        val h = host()
        loadSample(h)
        h.dispatch(VoiceEvent.Match("en", "female", 3004L))
        assertEquals("en-male", h.state.chosen?.voiceId)
        assertTrue(h.state.chosen?.fallback!!)
    }

    @Test
    fun `match on empty candidate list stays empty`() {
        val h = host()
        h.dispatch(VoiceEvent.LoadCandidates(emptyList()))
        h.dispatch(VoiceEvent.Match("zh", "male", 3005L))
        assertNull(h.state.chosen)
        assertEquals(VoiceMark.EMPTY, h.lastMark)
        assertEquals(VoiceStage.Empty, h.stage)
    }

    @Test
    fun `match before candidates loaded stays empty`() {
        val h = host()
        h.dispatch(VoiceEvent.Match("zh", "male", 3006L))
        assertEquals(VoiceMark.EMPTY, h.lastMark)
        assertEquals(VoiceStage.Empty, h.stage)
    }

    @Test
    fun `blank language fails and counts invalid`() {
        val h = host()
        loadSample(h)
        h.dispatch(VoiceEvent.Match("  ", "male", 3007L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(VoiceMark.INVALID, h.lastMark)
        assertEquals(VoiceStage.Failed, h.stage)
    }

    @Test
    fun `blank gender fails and counts invalid`() {
        val h = host()
        loadSample(h)
        h.dispatch(VoiceEvent.Match("zh", "", 3008L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals("language and gender must be non-blank", h.reason)
        assertEquals(VoiceStage.Failed, h.stage)
    }

    @Test
    fun `reset clears candidates and chosen`() {
        val h = host()
        loadSample(h)
        h.dispatch(VoiceEvent.Match("zh", "male", 3009L))
        h.dispatch(VoiceEvent.Reset)
        assertEquals(0, h.state.candidates.size)
        assertNull(h.state.chosen)
        assertEquals(VoiceStage.Empty, h.stage)
    }

    // 主路径：事件时刻 0L 等号为非负下限，合法落账，快照时刻落零。
    @Test
    fun `zero event ms accepted lower bound`() {
        val h = host()
        loadSample(h)
        h.dispatch(VoiceEvent.Match("zh", "male", 0L))
        assertEquals("zh-male", h.state.chosen?.voiceId)
        assertEquals(0L, h.state.lastEventMs)
    }

    // 边界：单候选表语种命中、性别缺档，回退该语种首条并记 fallback。
    @Test
    fun `single candidate language only fallback`() {
        val h = host()
        h.dispatch(VoiceEvent.LoadCandidates(listOf(candidate("zh-m", "zh", "male", "单候选"))))
        h.dispatch(VoiceEvent.Match("zh", "female", 3010L))
        assertEquals("zh-m", h.state.chosen?.voiceId)
        assertTrue(h.state.chosen?.fallback!!)
    }
}
