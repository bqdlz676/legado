package io.legado.app.core.host.ttsblank

import io.legado.app.core.host.ttsblank.BlankCause
import io.legado.app.core.host.ttsblank.TtsblankEvent
import io.legado.app.core.host.ttsblank.TtsblankStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读空态纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TtsblankHostTest {

    private fun host() = TtsblankHost()

    @Test
    fun `initial stage empty with no cause`() {
        val h = host()
        assertEquals(BlankCause.None, h.state.cause)
        assertEquals("", h.state.copyKey)
        assertFalse(h.state.enginePresent)
        assertEquals(TtsblankStage.Empty, h.stage)
    }

    @Test
    fun `all good lands ready with ready copy key`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("春天来了", 600, true, 4000L))
        assertEquals(BlankCause.None, h.state.cause)
        assertEquals("tts.ready", h.state.copyKey)
        assertEquals("", h.state.suggestion)
        assertTrue(h.state.textNonEmpty)
        assertTrue(h.state.rateValid)
        assertTrue(h.state.enginePresent)
        assertEquals(TtsblankStage.Ready, h.stage)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `empty text lands empty text cause`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("", 600, true, 4001L))
        assertEquals(BlankCause.EmptyText, h.state.cause)
        assertEquals("tts.blank.empty_text", h.state.copyKey)
        assertEquals("先加入要朗读的章节内容", h.state.suggestion)
        assertEquals(1, h.stats.emptyTextCount)
        assertEquals(TtsblankStage.Empty, h.stage)
    }

    @Test
    fun `whitespace only text counts as empty`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("   \n\t ", 600, true, 4002L))
        assertEquals(BlankCause.EmptyText, h.state.cause)
        assertFalse(h.state.textNonEmpty)
    }

    @Test
    fun `zero rate lands rate invalid cause`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("一段正文", 0, true, 4003L))
        assertEquals(BlankCause.RateInvalid, h.state.cause)
        assertEquals("tts.blank.rate_invalid", h.state.copyKey)
        assertEquals("把语速调到有效范围后再试", h.state.suggestion)
        assertEquals(1, h.stats.rateInvalidCount)
        assertEquals(TtsblankStage.Empty, h.stage)
    }

    @Test
    fun `negative rate lands rate invalid cause`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("一段正文", -20, true, 4004L))
        assertEquals(BlankCause.RateInvalid, h.state.cause)
        assertFalse(h.state.rateValid)
    }

    @Test
    fun `missing engine lands no engine cause`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("一段正文", 600, false, 4005L))
        assertEquals(BlankCause.NoEngine, h.state.cause)
        assertEquals("tts.blank.no_engine", h.state.copyKey)
        assertEquals("安装或启用一个朗读引擎", h.state.suggestion)
        assertEquals(1, h.stats.noEngineCount)
        assertEquals(TtsblankStage.Empty, h.stage)
    }

    @Test
    fun `empty text wins over rate invalid and missing engine`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("", 0, false, 4006L))
        assertEquals(BlankCause.EmptyText, h.state.cause)
        assertEquals(1, h.stats.emptyTextCount)
        assertEquals(0, h.stats.rateInvalidCount)
        assertEquals(0, h.stats.noEngineCount)
    }

    @Test
    fun `rate invalid wins over missing engine`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("一段正文", 0, false, 4007L))
        assertEquals(BlankCause.RateInvalid, h.state.cause)
        assertEquals(0, h.stats.noEngineCount)
    }

    @Test
    fun `context over length fails and counts invalid`() {
        val h = host()
        val longText = "a".repeat(513)
        h.dispatch(TtsblankEvent.Assess(longText, 600, true, 4008L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals("context too long", h.reason)
        assertEquals(TtsblankStage.Failed, h.stage)
    }

    @Test
    fun `positive but out of band rate degrades`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("一段正文", 30, true, 4009L))
        assertEquals(BlankCause.None, h.state.cause)
        assertFalse(h.state.rateValid)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(TtsblankStage.Degraded, h.stage)
    }

    @Test
    fun `high out of band rate also degrades`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("一段正文", 2000, true, 4010L))
        assertEquals(TtsblankStage.Degraded, h.stage)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `event total counts every dispatched event`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("甲", 600, true, 4011L))
        h.dispatch(TtsblankEvent.Assess("", 600, true, 4012L))
        // eventTotal 每条 dispatch +1（主件 35），两条事件合计 2。
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `reset returns to initial snapshot`() {
        val h = host()
        h.dispatch(TtsblankEvent.Assess("甲", 600, true, 4013L))
        h.dispatch(TtsblankEvent.Reset)
        assertEquals(BlankCause.None, h.state.cause)
        assertEquals("", h.state.copyKey)
        assertEquals(TtsblankStage.Empty, h.stage)
    }
}
