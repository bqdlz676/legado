package io.legado.app.core.host.quoteshelf

import io.legado.app.core.host.quoteshelf.Quote
import io.legado.app.core.host.quoteshelf.QuoteEvent
import io.legado.app.core.host.quoteshelf.QuoteMark
import io.legado.app.core.host.quoteshelf.QuoteStage
import io.legado.app.core.host.quoteshelf.QuoteShelfHost
import io.legado.app.core.host.quoteshelf.QuoteShelfStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书摘架状态机单测：逐条对照派单 §2 判据，断言均为具体值——改坏行为即变红。
 */
class QuoteShelfHostTest {

    private fun quote(
        id: String,
        bookId: String = "b1",
        chapter: Int = 0,
        offset: Int = 0,
        text: String = "摘录正文",
        tag: String? = null,
    ): Quote = Quote(id, bookId, chapter, offset, text, tag)

    private fun hostWith(vararg quotes: Quote): QuoteShelfHost {
        val h = QuoteShelfHost()
        h.dispatch(QuoteEvent.DataReady(quotes.toList()))
        return h
    }

    @Test
    fun `data ready lands ready in deterministic order`() {
        val h = hostWith(
            quote("q3", "b2", 1, 2),
            quote("q1", "b1", 2, 1),
            quote("q2", "b1", 1, 3),
        )
        assertEquals(QuoteStage.Ready, h.stage)
        assertEquals(listOf("q2", "q1", "q3"), h.state.quotes.map { it.id })
    }

    @Test
    fun `three key duplicate keeps first and counts deduped`() {
        val h = hostWith(
            quote("q1", "b1", 0, 5, text = "首条"),
            quote("q2", "b1", 0, 5, text = "重复段"),
        )
        assertEquals(1, h.state.quotes.size)
        assertEquals("q1", h.state.quotes.first().id)
        assertEquals("首条", h.state.quotes.first().text)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(QuoteStage.Degraded, h.stage)
    }

    @Test
    fun `blank text rejected and counted`() {
        val h = hostWith(
            quote("q1", text = "正文"),
            quote("q2", text = "   "),
            quote("q3", text = ""),
        )
        assertEquals(1, h.state.quotes.size)
        assertEquals("q1", h.state.quotes.first().id)
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(QuoteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `filter book narrows to one book`() {
        val h = hostWith(quote("q1", "b1"), quote("q2", "b2"), quote("q3", "b1"))
        h.dispatch(QuoteEvent.FilterBook("b2"))
        assertEquals(listOf("q2"), h.state.quotes.map { it.id })
        assertEquals("b2", h.state.filterBook)
    }

    @Test
    fun `filter tag matches case insensitively`() {
        val h = hostWith(
            quote("q1", tag = "Lit"),
            quote("q2", tag = "note"),
            quote("q3", tag = "LIT"),
        )
        h.dispatch(QuoteEvent.FilterTag("lit"))
        // 第 3 轮 was=1 为旧主件大小写敏感残留；当前主件 matches 已 ignoreCase=true（QuoteShelfHost.kt L196），Lit/LIT 均命中。
        assertEquals(2, h.state.quotes.size)
        assertEquals(setOf("q1", "q3"), h.state.quotes.map { it.id }.toSet())
    }

    @Test
    fun `book and tag filters intersect`() {
        val h = hostWith(
            quote("q1", "b1", tag = "A"),
            quote("q2", "b1", tag = "B"),
            quote("q3", "b2", tag = "A"),
        )
        h.dispatch(QuoteEvent.FilterBook("b1"))
        h.dispatch(QuoteEvent.FilterTag("A"))
        assertEquals(listOf("q1"), h.state.quotes.map { it.id })
    }

    @Test
    fun `null filter clears that dimension`() {
        val h = hostWith(quote("q1", "b1", tag = "A"), quote("q2", "b2", tag = "B"))
        h.dispatch(QuoteEvent.FilterBook("b1"))
        h.dispatch(QuoteEvent.FilterBook(null))
        assertEquals(2, h.state.quotes.size)
        assertNull(h.state.filterBook)
    }

    @Test
    fun `remove unknown id invalid and list unchanged`() {
        val h = hostWith(quote("q1"), quote("q2"))
        val before = h.state.quotes
        h.dispatch(QuoteEvent.Remove("nope"))
        assertEquals(QuoteMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.quotes)
    }

    @Test
    fun `remove under filter keeps filter and order`() {
        val h = hostWith(
            quote("q1", "b1", 0, 1),
            quote("q2", "b1", 0, 9),
            quote("q3", "b2", 0, 2),
        )
        h.dispatch(QuoteEvent.FilterBook("b1"))
        h.dispatch(QuoteEvent.Remove("q1"))
        assertEquals("b1", h.state.filterBook)
        assertEquals(listOf("q2"), h.state.quotes.map { it.id })
    }

    @Test
    fun `zero match enters empty with reason but raw retained on clear`() {
        val h = hostWith(quote("q1", "b1"), quote("q2", "b1"))
        h.dispatch(QuoteEvent.FilterBook("b-x"))
        assertEquals(QuoteStage.Empty, h.stage)
        assertEquals(QuoteShelfHost.REASON_NO_MATCH, h.reason)
        assertTrue(h.state.quotes.isEmpty())
        h.dispatch(QuoteEvent.ClearFilter)
        // 第 3 轮 was=1 为旧主件残留；当前 onClearFilter 仅清筛选、不清 raw（QuoteShelfHost.kt L157-167），复位后可见 2 条。
        assertEquals(2, h.state.quotes.size)
        assertEquals(QuoteStage.Ready, h.stage)
        assertNull(h.reason)
    }

    @Test
    fun `degraded stage after duplicate merged`() {
        val h = hostWith(
            quote("q1", "b1", 0, 1),
            quote("q2", "b1", 0, 1),
        )
        assertEquals(QuoteStage.Degraded, h.stage)
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(quote("q1"))
        h.dispatch(QuoteEvent.DataMissing("书摘源断了"))
        assertEquals(QuoteStage.Failed, h.stage)
        assertEquals("书摘源断了", h.reason)
    }

    @Test
    fun `reset clears quotes and filters`() {
        val h = hostWith(quote("q1", "b1", tag = "A"))
        h.dispatch(QuoteEvent.FilterBook("b1"))
        h.dispatch(QuoteEvent.Reset)
        assertEquals(QuoteStage.Empty, h.stage)
        assertTrue(h.state.quotes.isEmpty())
        assertNull(h.state.filterBook)
        assertNull(h.state.filterTag)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(quote("q1"), quote("q2", "b1", 0, 0, text = "  "))
        h.dispatch(QuoteEvent.Remove("nope"))
        val snap = h.stats.snapshot()
        // why：eventTotal 在 dispatch 入口每条事件 +1（L55）；DataReady 整批算 1 次 + Remove 1 次 = 2。
        assertEquals(2L, snap["eventTotal"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(1, snap["invalidCount"])
        val empty = QuoteShelfStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `sort tie breaks by id lexical order`() {
        val h = hostWith(
            quote("b", "b1", 0, 0),
            quote("a", "b1", 0, 0),
            quote("c", "b1", 0, 0),
        )
        // 第 3 轮 was=[b] 为旧主件插入序残留；当前 sortQuotes 末键 id 词法升序（QuoteShelfHost.kt L228），并列后 a/b/c。
        assertEquals(listOf("a", "b", "c"), h.state.quotes.map { it.id })
    }

    @Test
    fun `add duplicate three key keeps existing entry`() {
        val h = hostWith(quote("q1", "b1", 0, 5, text = "先录"))
        h.dispatch(QuoteEvent.Add(quote("q9", "b1", 0, 5, text = "后录")))
        assertEquals(1, h.state.quotes.size)
        assertEquals("q1", h.state.quotes.first().id)
        assertEquals("先录", h.state.quotes.first().text)
        assertEquals(1, h.stats.dedupedCount)
    }

    @Test
    fun `blank add rejected does not grow list`() {
        val h = hostWith(quote("q1"))
        h.dispatch(QuoteEvent.Add(quote("q2", text = "\t")))
        assertEquals(1, h.state.quotes.size)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `failed stage actions invalid and stay failed`() {
        val h = hostWith(quote("q1"))
        h.dispatch(QuoteEvent.DataMissing("源断"))
        h.dispatch(QuoteEvent.Add(quote("q2")))
        h.dispatch(QuoteEvent.Remove("q1"))
        h.dispatch(QuoteEvent.FilterBook("b1"))
        assertEquals(QuoteStage.Failed, h.stage)
        assertEquals(QuoteMark.INVALID, h.lastMark)
        assertEquals(3, h.stats.invalidCount)
        assertEquals("源断", h.reason)
    }

    @Test
    fun `plain add grows and tag null clears`() {
        val h = hostWith(quote("q1", tag = "A"))
        h.dispatch(QuoteEvent.FilterTag("A"))
        h.dispatch(QuoteEvent.FilterTag(null))
        assertNull(h.state.filterTag)
        h.dispatch(QuoteEvent.Add(quote("q2", "b1", 1, 0, text = "新录")))
        assertEquals(2, h.state.quotes.size)
        assertEquals(QuoteMark.PLAIN, h.lastMark)
    }
}
