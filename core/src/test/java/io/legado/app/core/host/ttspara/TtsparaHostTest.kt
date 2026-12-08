package io.legado.app.core.host.ttspara

import io.legado.app.core.host.ttspara.TtsparaEvent
import io.legado.app.core.host.ttspara.TtsparaStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读段落队列纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TtsparaHostTest {

    private fun host() = TtsparaHost()

    private fun load(h: TtsparaHost, rate: Int = 600) {
        h.dispatch(TtsparaEvent.LoadContext(rate))
    }

    @Test
    fun `initial stage empty with zero blocks`() {
        val h = host()
        assertEquals(0, h.state.blocks.size)
        assertFalse(h.state.loaded)
        assertEquals(TtsparaStage.Empty, h.stage)
    }

    @Test
    fun `load context lands ready with rate`() {
        val h = host()
        load(h, rate = 600)
        assertEquals(600, h.state.charsPerMin)
        assertTrue(h.state.loaded)
        assertEquals(TtsparaStage.Ready, h.stage)
    }

    @Test
    fun `single sentence keeps offsets and estimates ms`() {
        val h = host()
        load(h)
        h.dispatch(TtsparaEvent.Compose("春天来了。", 1000L))
        assertEquals(1, h.state.blocks.size)
        val sentence = h.state.blocks[0].sentences[0]
        assertEquals("春天来了。", sentence.text)
        assertEquals(0, sentence.start)
        assertEquals(5, sentence.end)
        assertEquals(5, sentence.charCount)
        assertEquals(500, sentence.estMs)
        assertEquals(TtsparaStage.Ready, h.stage)
    }

    @Test
    fun `two sentences chain offsets without gap`() {
        val h = host()
        load(h)
        h.dispatch(TtsparaEvent.Compose("春天来了。花开了。", 1001L))
        val block = h.state.blocks[0]
        assertEquals(2, block.sentences.size)
        assertEquals(0, block.sentences[0].start)
        assertEquals(5, block.sentences[0].end)
        assertEquals(5, block.sentences[1].start)
        assertEquals(9, block.sentences[1].end)
        assertEquals(900, block.estMs)
    }

    @Test
    fun `two paragraphs split at newline`() {
        val h = host()
        load(h)
        h.dispatch(TtsparaEvent.Compose("甲。\n乙。", 1002L))
        assertEquals(2, h.state.blocks.size)
        assertEquals(0, h.state.blocks[0].start)
        assertEquals(2, h.state.blocks[0].end)
        assertEquals(3, h.state.blocks[1].start)
        assertEquals(5, h.state.blocks[1].end)
        assertEquals(2, h.stats.paragraphCount)
    }

    @Test
    fun `paragraph duration equals sentence duration sum`() {
        val h = host()
        load(h, rate = 600)
        h.dispatch(TtsparaEvent.Compose("一二三四。五六七八。", 1003L))
        val block = h.state.blocks[0]
        assertEquals(10, block.charCount)
        assertEquals(1000, block.estMs)
        assertEquals(500, block.sentences[0].estMs)
        assertEquals(500, block.sentences[1].estMs)
    }

    @Test
    fun `trailing unclosed sentence degrades`() {
        val h = host()
        load(h)
        h.dispatch(TtsparaEvent.Compose("春天来了", 1004L))
        assertEquals(1, h.state.blocks.size)
        assertEquals(1, h.state.blocks[0].sentences.size)
        assertEquals(TtsparaStage.Degraded, h.stage)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `semicolon also acts as sentence boundary`() {
        val h = host()
        load(h)
        h.dispatch(TtsparaEvent.Compose("甲；乙。", 1005L))
        assertEquals(2, h.state.blocks[0].sentences.size)
        assertEquals(0, h.state.blocks[0].sentences[0].start)
        assertEquals(2, h.state.blocks[0].sentences[0].end)
        assertEquals(2, h.state.blocks[0].sentences[1].start)
        assertEquals(5, h.state.blocks[0].sentences[1].end)
    }

    @Test
    fun `whitespace only paragraph is skipped`() {
        val h = host()
        load(h)
        h.dispatch(TtsparaEvent.Compose("甲。\n \n乙。", 1006L))
        assertEquals(2, h.state.blocks.size)
        assertEquals(5, h.state.blocks[1].start)
        assertEquals(7, h.state.blocks[1].end)
    }

    @Test
    fun `empty text lands empty and counts placeholder`() {
        val h = host()
        load(h)
        h.dispatch(TtsparaEvent.Compose("", 1007L))
        assertEquals(0, h.state.blocks.size)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals(TtsparaStage.Empty, h.stage)
    }

    @Test
    fun `compose before context loaded stays empty`() {
        val h = host()
        h.dispatch(TtsparaEvent.Compose("随便一句。", 1008L))
        assertEquals(0, h.state.blocks.size)
        assertEquals("no-context", h.lastHint)
        assertEquals(TtsparaStage.Empty, h.stage)
    }

    @Test
    fun `zero rate fails and counts invalid`() {
        val h = host()
        h.dispatch(TtsparaEvent.LoadContext(0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(TtsparaStage.Failed, h.stage)
    }

    @Test
    fun `negative rate fails with reason`() {
        val h = host()
        h.dispatch(TtsparaEvent.LoadContext(-12))
        assertEquals(1, h.stats.invalidCount)
        assertEquals("chars per minute must be positive", h.reason)
        assertEquals(TtsparaStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event`() {
        val h = host()
        load(h)
        h.dispatch(TtsparaEvent.Compose("句子。", 1009L))
        h.dispatch(TtsparaEvent.Compose("又一句。", 1010L))
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.finishedCount)
        assertEquals(2, h.stats.sentenceCount)
    }

    @Test
    fun `reset clears loaded context and blocks`() {
        val h = host()
        load(h)
        h.dispatch(TtsparaEvent.Compose("句子。", 1011L))
        h.dispatch(TtsparaEvent.Reset)
        assertFalse(h.state.loaded)
        assertEquals(0, h.state.blocks.size)
        assertEquals(TtsparaStage.Empty, h.stage)
    }
}
