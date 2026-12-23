package io.legado.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读游标夹取与既有纯函数回归：不绑定 Android，直接调用内部顶层函数。
 */
class ReadAloudIndexGuardTest {

    @Test
    fun `clampSpeechIndex clamps negative and overflow, empty list returns minus one`() {
        assertEquals(-1, clampSpeechIndex(0, 0))
        assertEquals(-1, clampSpeechIndex(-3, 0))
        assertEquals(0, clampSpeechIndex(-1, 5))
        assertEquals(0, clampSpeechIndex(0, 5))
        assertEquals(4, clampSpeechIndex(4, 5))
        assertEquals(4, clampSpeechIndex(9, 5))
        assertEquals(2, clampSpeechIndex(2, 5))
    }

    @Test
    fun `sentence start tolerates empty text and stale position`() {
        assertEquals(0, findReadAloudSentenceStart("", Int.MAX_VALUE))
        assertEquals(0, findReadAloudSentenceStart("只有一段", Int.MAX_VALUE))
        assertEquals(0, findReadAloudSentenceStart("第一句。第二句", -1))
    }

    @Test
    fun `speech chunk keeps paragraph intact at engine limit`() {
        val text = "短句。再来一句。"
        assertEquals(text.length, speechChunkEnd(text, 0, Int.MAX_VALUE))
        val longText = "字".repeat(5000)
        val end = speechChunkEnd(longText, 0, 2000)
        assertTrue(end <= 2000)
        assertTrue(end > 0)
    }

    @Test
    fun `pause duration clamps to allowed range`() {
        assertEquals(0, normalizeHttpTtsPauseDuration(-5))
        assertEquals(0, normalizeHttpTtsPauseDuration(0))
        assertEquals(MAX_HTTP_TTS_PAUSE_MS, normalizeHttpTtsPauseDuration(99_999))
        assertEquals(3_000, normalizeHttpTtsPauseDuration(3_000))
    }

    @Test
    fun `queue capacity honors max queue size`() {
        assertTrue(hasHttpTtsQueueCapacity(0, 1))
        assertTrue(hasHttpTtsQueueCapacity(MAX_HTTP_TTS_PLAYER_QUEUE_SIZE - 1, 1))
        assertFalse(hasHttpTtsQueueCapacity(MAX_HTTP_TTS_PLAYER_QUEUE_SIZE, 1))
        assertFalse(hasHttpTtsQueueCapacity(0, MAX_HTTP_TTS_PLAYER_QUEUE_SIZE + 1))
    }

    @Test
    fun `media session id parses session and index prefixes`() {
        assertEquals(12L, httpTtsMediaSessionId("http-tts:12:3") ?: -1L)
        assertEquals(7L, httpTtsMediaSessionId("http-tts-pause:7:1500") ?: -1L)
        assertEquals(null, httpTtsMediaSessionId("http-tts:abc:1"))
        assertEquals(null, httpTtsMediaSessionId("other:1:2"))
    }
}
