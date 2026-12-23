package io.legado.app.core.host.booksummary

import io.legado.app.core.host.booksummary.BookSummaryEvent
import io.legado.app.core.host.booksummary.BookSummaryHost
import io.legado.app.core.host.booksummary.BookSummaryMark
import io.legado.app.core.host.booksummary.BookSummaryStage
import io.legado.app.core.host.booksummary.SummaryMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书籍摘要状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯 JVM 固定数据，不读系统时钟。
 */
class BookSummaryHostTest {

    private fun meta(
        title: String = "山海拾遗",
        wordCount: Long = 12_000L,
        status: String = "连载",
    ): SummaryMeta = SummaryMeta(
        title = title,
        author = "佚名",
        wordCount = wordCount,
        status = status,
    )

    @Test
    fun `fresh host starts empty`() {
        val h = BookSummaryHost()
        assertEquals(BookSummaryStage.Empty, h.stage)
        assertTrue(h.state.abstractText.isEmpty())
        assertFalse(h.state.hasCover)
        assertEquals(null, h.state.meta)
    }

    @Test
    fun `load valid meta reaches ready`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta()))
        assertEquals(BookSummaryStage.Ready, h.stage)
        assertEquals("山海拾遗", h.state.meta?.title)
        assertEquals(12_000L, h.state.meta?.wordCount)
        assertEquals("连载", h.state.meta?.status)
    }

    @Test
    fun `negative word count falls back to zero and counts invalid`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta(wordCount = -9L)))
        assertEquals(0L, h.state.meta?.wordCount)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BookSummaryStage.Degraded, h.stage)
    }

    @Test
    fun `illegal status falls back to unknown and counts invalid`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta(status = "连载中")))
        assertEquals("未知", h.state.meta?.status)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `both word count and status invalid count two invalid`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta(wordCount = -3L, status = "完结中")))
        assertEquals(0L, h.state.meta?.wordCount)
        assertEquals("未知", h.state.meta?.status)
        assertEquals(2, h.stats.invalidCount)
    }

    @Test
    fun `set abstract normal text accepted`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta()))
        h.dispatch(BookSummaryEvent.SetAbstract("一卷山海一卷灯。"))
        assertEquals("一卷山海一卷灯。", h.state.abstractText)
        assertEquals(0, h.stats.truncatedCount)
        assertEquals(0, h.stats.blankCount)
    }

    @Test
    fun `abstract over six hundred chars truncated with ellipsis`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta()))
        val longText = "山".repeat(601)
        h.dispatch(BookSummaryEvent.SetAbstract(longText))
        assertEquals(601, h.state.abstractText.length)
        assertTrue(h.state.abstractText.endsWith("…"))
        assertEquals(1, h.stats.truncatedCount)
        assertEquals(BookSummaryMark.TRUNCATED, h.lastMark)
    }

    @Test
    fun `abstract exactly six hundred chars not truncated`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta()))
        val exact = "海".repeat(600)
        h.dispatch(BookSummaryEvent.SetAbstract(exact))
        assertEquals(600, h.state.abstractText.length)
        assertEquals(0, h.stats.truncatedCount)
    }

    @Test
    fun `blank abstract renders empty string and counts blank`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta()))
        h.dispatch(BookSummaryEvent.SetAbstract("   "))
        assertEquals("", h.state.abstractText)
        assertEquals(1, h.stats.blankCount)
        assertEquals(BookSummaryMark.BLANK, h.lastMark)
        assertEquals(BookSummaryStage.Degraded, h.stage)
    }

    @Test
    fun `set abstract before load is rejected`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.SetAbstract("未落书籍。"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("", h.state.abstractText)
        assertEquals(BookSummaryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `set cover before load is rejected`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.SetCover(true))
        assertEquals(1, h.stats.rejectedCount)
        assertFalse(h.state.hasCover)
    }

    @Test
    fun `set cover after load sets flag`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta()))
        h.dispatch(BookSummaryEvent.SetCover(true))
        assertTrue(h.state.hasCover)
    }

    @Test
    fun `clear empties meta abstract and cover`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta()))
        h.dispatch(BookSummaryEvent.SetAbstract("已写简介。"))
        h.dispatch(BookSummaryEvent.SetCover(true))
        h.dispatch(BookSummaryEvent.Clear)
        assertEquals(null, h.state.meta)
        assertEquals("", h.state.abstractText)
        assertFalse(h.state.hasCover)
        assertEquals(BookSummaryStage.Empty, h.stage)
    }

    @Test
    fun `reset returns to initial snapshot`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta()))
        h.dispatch(BookSummaryEvent.SetCover(true))
        h.dispatch(BookSummaryEvent.Reset)
        assertEquals(null, h.state.meta)
        assertFalse(h.state.hasCover)
        assertEquals(BookSummaryStage.Empty, h.stage)
    }

    @Test
    fun `load another book resets previous abstract and cover`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta()))
        h.dispatch(BookSummaryEvent.SetAbstract("旧简介。"))
        h.dispatch(BookSummaryEvent.SetCover(true))
        h.dispatch(BookSummaryEvent.Load(meta(title = "新卷", status = "完结")))
        assertEquals("", h.state.abstractText)
        assertFalse(h.state.hasCover)
        assertEquals("新卷", h.state.meta?.title)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = BookSummaryHost()
        h.dispatch(BookSummaryEvent.Load(meta()))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(0, snap["truncatedCount"])
        assertEquals(0, snap["blankCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["rejectedCount"])
    }
}
