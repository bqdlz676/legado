package io.legado.app.core.host.quotecopy

import io.legado.app.core.host.quotecopy.QuoteEvent
import io.legado.app.core.host.quotecopy.QuoteInput
import io.legado.app.core.host.quotecopy.QuoteStage
import io.legado.app.core.host.quotecopy.QuoteVerdict
import io.legado.app.core.host.quotecopy.QuotecopyHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摘录复制文案单测：正例（四要素齐全拼装）/ 边界（缺项省略、时间入参为负、空白要素）/
 * 非法（无摘录正文、上下文缺失）三类齐，断言均为具体值。
 */
class QuotecopyHostTest {

    private fun host() = QuotecopyHost()

    private fun input(
        excerpt: String = "折戟沉沙铁未销",
        book: String? = "唐诗三百首",
        chapter: String? = "赤壁",
        page: String? = "第 12 页",
        nowMs: Long = 0L,
    ) = QuoteInput(excerpt = excerpt, bookTitle = book, chapterTitle = chapter, pageLabel = page, nowMs = nowMs)

    @Test
    fun `full elements build five lines ready`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input()))
        assertEquals(QuoteStage.Ready, h.stage)
        assertEquals(QuoteVerdict.PLAIN, h.lastMark)
        assertEquals(5, h.state.block.lines.size)
        assertEquals(4, h.state.providedCount)
    }

    @Test
    fun `excerpt wrapped in corner brackets as first line`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input()))
        assertEquals("「折戟沉沙铁未销」", h.state.block.lines.first())
    }

    @Test
    fun `missing book omitted from lines`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input(book = null)))
        assertEquals(QuoteStage.Degraded, h.stage)
        assertTrue(h.state.block.lines.none { it.startsWith("《") })
        assertEquals(3, h.state.providedCount)
        assertEquals(1, h.stats.omittedCount)
    }

    @Test
    fun `missing chapter omitted from lines`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input(chapter = null)))
        assertTrue(h.state.block.lines.none { it.startsWith("章节：") })
    }

    @Test
    fun `missing page omitted from lines`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input(page = null)))
        assertTrue(h.state.block.lines.none { it.startsWith("页码：") })
    }

    @Test
    fun `negative now ms omits time line`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input(nowMs = -1L)))
        assertTrue(h.state.block.lines.none { it.startsWith("摘录时间：") })
        assertEquals(3, h.state.providedCount)
    }

    @Test
    fun `no blank line left after omission`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input(book = null, chapter = null)))
        assertTrue(h.state.block.lines.none { it.isBlank() })
        assertFalse(h.state.block.text.contains("\n\n"))
    }

    @Test
    fun `blank excerpt settles empty`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input(excerpt = "   ")))
        assertEquals(QuoteStage.Empty, h.stage)
        assertTrue(h.state.block.lines.isEmpty())
        assertEquals(0, h.state.providedCount)
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(QuoteEvent.DataMissing("book meta offline"))
        assertEquals(QuoteStage.Failed, h.stage)
        assertEquals("book meta offline", h.reason)
        assertEquals(QuoteVerdict.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears block`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input()))
        h.dispatch(QuoteEvent.Reset)
        assertEquals(QuoteStage.Empty, h.stage)
        assertTrue(h.state.block.lines.isEmpty())
    }

    @Test
    fun `blank book title treated missing`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input(book = "   ")))
        assertTrue(h.state.block.lines.none { it.startsWith("《") })
    }

    @Test
    fun `element order book chapter page time`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input()))
        val lines = h.state.block.lines
        val bookIdx = lines.indexOfFirst { it.startsWith("《") }
        val chapterIdx = lines.indexOfFirst { it.startsWith("章节：") }
        val pageIdx = lines.indexOfFirst { it.startsWith("页码：") }
        val timeIdx = lines.indexOfFirst { it.startsWith("摘录时间：") }
        assertTrue(bookIdx < chapterIdx)
        assertTrue(chapterIdx < pageIdx)
        assertTrue(pageIdx < timeIdx)
    }

    @Test
    fun `epoch zero formats nineteen seventy utc`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input(nowMs = 0L)))
        assertTrue(h.state.block.text.contains("1970-01-01 00:00:00"))
    }

    @Test
    fun `partial compose marks degraded and partial verdict`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input(chapter = null, page = null)))
        assertEquals(QuoteStage.Degraded, h.stage)
        assertEquals(QuoteVerdict.PARTIAL, h.lastMark)
        assertEquals(2, h.stats.omittedCount)
    }

    @Test
    fun `text joins lines with newline`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input(book = null)))
        assertEquals(h.state.block.lines.joinToString("\n"), h.state.block.text)
    }

    @Test
    fun `stats record compose count and line count`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input()))
        h.dispatch(QuoteEvent.Compose(input(page = null)))
        assertEquals(2, h.stats.composeCount)
        assertEquals(9, h.stats.lineCount)
        assertTrue(h.stats.snapshot().containsKey("omittedCount"))
    }

    @Test
    fun `event total and snapshot fields`() {
        val h = host()
        h.dispatch(QuoteEvent.Compose(input()))
        h.dispatch(QuoteEvent.Compose(input(page = null)))
        assertEquals(2, h.stats.eventTotal)
        val snapshot = h.stats.snapshot()
        assertTrue(snapshot.containsKey("composeCount"))
        assertTrue(snapshot.containsKey("lineCount"))
        assertTrue(snapshot.containsKey("eventTotal"))
    }

    @Test
    fun `failed then reset and nonzero epoch`() {
        val h = host()
        h.dispatch(QuoteEvent.DataMissing("meta offline"))
        h.dispatch(QuoteEvent.Reset)
        assertEquals(QuoteStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(QuoteVerdict.PLAIN, h.lastMark)

        val h2 = host()
        h2.dispatch(QuoteEvent.Compose(input(nowMs = 86_400_000L)))
        assertTrue(h2.state.block.text.contains("1970-01-02 00:00:00"))
    }
}
