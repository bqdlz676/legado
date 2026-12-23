package io.legado.app.core.host.layoutscan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 正文切块纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LayoutscanHostTest {

    private fun host() = LayoutscanHost()

    private fun define(h: LayoutscanHost) {
        h.dispatch(ScanEvent.Define(headingMax = 6, maxLineLen = 20, nowMs = 0L))
    }

    @Test
    fun `initial state empty with zero counters`() {
        val h = host()
        assertEquals(0, h.state.blockCount)
        assertEquals(0, h.state.proseCount)
        assertFalse(h.state.degraded)
        assertEquals(ScanStage.Empty, h.stage)
    }

    @Test
    fun `define thresholds lands ready and configured`() {
        val h = host()
        define(h)
        assertTrue(h.state.configured)
        assertEquals(ScanStage.Ready, h.stage)
    }

    @Test
    fun `plain sentence classified prose`() {
        val h = host()
        define(h)
        h.dispatch(ScanEvent.FeedLine("这是一段普通的正文叙述文字。", nowMs = 1L))
        assertEquals(1, h.state.blockCount)
        assertEquals(BlockKind.PROSE, h.state.blocks[0].kind)
        assertEquals(1, h.state.proseCount)
        assertEquals(ScanMark.PROSE, h.lastMark)
    }

    @Test
    fun `blank line skipped without block`() {
        val h = host()
        define(h)
        h.dispatch(ScanEvent.FeedLine("   ", nowMs = 2L))
        assertEquals(0, h.state.blockCount)
        assertEquals(1, h.stats.blankCount)
        assertEquals(ScanMark.BLANK, h.lastMark)
    }

    @Test
    fun `opening quote mark classified quote`() {
        val h = host()
        define(h)
        h.dispatch(ScanEvent.FeedLine("「子曰诗云」", nowMs = 3L))
        assertEquals(BlockKind.QUOTE, h.state.blocks[0].kind)
        assertEquals(1, h.state.quoteCount)
        assertEquals(ScanMark.QUOTE, h.lastMark)
    }

    @Test
    fun `short line without sentence ending classified heading`() {
        val h = host()
        define(h)
        h.dispatch(ScanEvent.FeedLine("第一章", nowMs = 4L))
        assertEquals(BlockKind.HEADING, h.state.blocks[0].kind)
        assertEquals(1, h.state.headingCount)
        assertEquals(ScanMark.HEADING, h.lastMark)
    }

    @Test
    fun `indented long line classified verse`() {
        val h = host()
        define(h)
        h.dispatch(ScanEvent.FeedLine("  举头望明月低头思故乡霜满天", nowMs = 5L))
        assertEquals(BlockKind.VERSE, h.state.blocks[0].kind)
        assertEquals(2, h.state.blocks[0].indent)
        assertEquals(1, h.state.verseCount)
    }

    @Test
    fun `heading boundary at threshold length`() {
        val h = host()
        define(h)
        h.dispatch(ScanEvent.FeedLine("一二三四五六", nowMs = 6L))
        h.dispatch(ScanEvent.FeedLine("一二三四五六七八", nowMs = 7L))
        assertEquals(BlockKind.HEADING, h.state.blocks[0].kind)
        assertEquals(BlockKind.PROSE, h.state.blocks[1].kind)
    }

    @Test
    fun `short line ending punctuation is prose not heading`() {
        val h = host()
        define(h)
        h.dispatch(ScanEvent.FeedLine("话说从头。", nowMs = 8L))
        assertEquals(BlockKind.PROSE, h.state.blocks[0].kind)
        assertEquals(1, h.state.proseCount)
    }

    @Test
    fun `overlong line degrades and marks long`() {
        val h = host()
        h.dispatch(ScanEvent.Define(headingMax = 6, maxLineLen = 10, nowMs = 9L))
        h.dispatch(ScanEvent.FeedLine("一二三四五六七八九十十一", nowMs = 10L))
        assertTrue(h.state.degraded)
        assertEquals(ScanStage.Degraded, h.stage)
        assertEquals(ScanMark.LONG, h.lastMark)
        assertEquals(1, h.stats.longCount)
    }

    @Test
    fun `non positive threshold fails and counts invalid`() {
        val h = host()
        h.dispatch(ScanEvent.Define(headingMax = 0, maxLineLen = 20, nowMs = 11L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ScanMark.INVALID, h.lastMark)
        assertEquals(ScanStage.Failed, h.stage)
    }

    @Test
    fun `feed before define stays off and empty`() {
        val h = host()
        h.dispatch(ScanEvent.FeedLine("随便一行", nowMs = 12L))
        assertEquals(ScanMark.OFF, h.lastMark)
        assertEquals(ScanStage.Empty, h.stage)
        assertEquals(0, h.stats.feedLines)
    }

    @Test
    fun `close with no blocks marks empty`() {
        val h = host()
        define(h)
        h.dispatch(ScanEvent.Close(nowMs = 13L))
        assertEquals(ScanMark.EMPTY, h.lastMark)
        assertEquals(0, h.state.blockCount)
    }

    @Test
    fun `reset clears blocks and restores empty`() {
        val h = host()
        define(h)
        h.dispatch(ScanEvent.FeedLine("「对话一句」", nowMs = 14L))
        h.dispatch(ScanEvent.Reset)
        assertEquals(0, h.state.blockCount)
        assertEquals(0, h.state.quoteCount)
        assertEquals(ScanStage.Empty, h.stage)
    }

    @Test
    fun `mixed lines accumulate four kind counts`() {
        val h = host()
        define(h)
        h.dispatch(ScanEvent.FeedLine("第一章", nowMs = 15L))
        h.dispatch(ScanEvent.FeedLine("「对话」", nowMs = 16L))
        h.dispatch(ScanEvent.FeedLine("  缩进诗行七字以上成一句", nowMs = 17L))
        h.dispatch(ScanEvent.FeedLine("正文一句收尾。", nowMs = 18L))
        assertEquals(4, h.state.blockCount)
        assertEquals(1, h.state.headingCount)
        assertEquals(1, h.state.quoteCount)
        assertEquals(1, h.state.verseCount)
        assertEquals(1, h.state.proseCount)
    }
}
