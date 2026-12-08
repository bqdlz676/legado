package io.legado.app.core.host.readingleaflet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 单页装填单测：断言均为具体值，覆盖正例 / 边界 / 非法三类。 */
class ReadingleafletHostTest {

    private fun style(
        charsPerLine: Int = 10,
        lineHeight: Int = 20,
        paragraphGap: Int = 1,
        indentChars: Int = 2,
        linesPerPage: Int = 5,
    ): LeafStyle = LeafStyle(charsPerLine, lineHeight, paragraphGap, indentChars, linesPerPage)

    private fun hostWith(vararg paragraphs: String, style: LeafStyle): ReadingleafletHost {
        val h = ReadingleafletHost()
        h.dispatch(LeafletEvent.ApplyStyle(style))
        h.dispatch(LeafletEvent.FillContent(paragraphs.toList()))
        return h
    }

    @Test
    fun `positive short paragraph fills one page with concrete tail`() {
        val h = hostWith("甲乙", style = style())
        assertEquals(LeafletStage.Ready, h.stage)
        assertEquals(1, h.state.pages.size)
        val page = h.state.pages.first()
        assertEquals(2, page.lineCount)
        assertEquals(2, page.filledChars)
        assertEquals(3, page.tailLines)
        assertEquals(0.6, page.tailRatio, 1e-9)
    }

    @Test
    fun `positive wrapped paragraph counts two lines`() {
        val h = hostWith("一二三四五六七八九十十一十二", style = style())
        val page = h.state.pages.first()
        assertEquals(3, page.lineCount)
        assertEquals(1, h.stats.wrappedParagraphCount)
    }

    @Test
    fun `boundary many paragraphs spill onto second page`() {
        val h = hostWith("甲", "乙", "丙", style = style(linesPerPage = 3))
        assertEquals(3, h.state.pages.size)
        assertEquals(2, h.state.pages[0].lineCount)
        assertEquals(2, h.state.pages[1].lineCount)
        assertEquals(2, h.state.pages[2].lineCount)
    }

    @Test
    fun `boundary empty paragraph occupies one blank line zero chars`() {
        val h = hostWith("", style = style())
        val page = h.state.pages.first()
        assertEquals(2, page.lineCount)
        assertEquals(0, page.filledChars)
    }

    @Test
    fun `degraded paragraph over one page is clamped`() {
        val h = hostWith("一二三四五六七八九十一二三四五六七八九十", style = style(linesPerPage = 2))
        assertEquals(LeafletStage.Degraded, h.stage)
        assertEquals(2, h.state.pages.first().lineCount)
        assertEquals(LeafletMark.DEGRADED, h.lastMark)
    }

    @Test
    fun `illegal fill without style rejected`() {
        val h = ReadingleafletHost()
        h.dispatch(LeafletEvent.FillContent(listOf("甲")))
        assertEquals(LeafletMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.pages.isEmpty())
    }

    @Test
    fun `illegal style zero chars per line rejected`() {
        val h = ReadingleafletHost()
        h.dispatch(LeafletEvent.ApplyStyle(style(charsPerLine = 0)))
        assertEquals(LeafletMark.INVALID, h.lastMark)
        assertNull(h.state.style)
    }

    @Test
    fun `illegal indent equal chars per line rejected`() {
        val h = ReadingleafletHost()
        h.dispatch(LeafletEvent.ApplyStyle(style(charsPerLine = 10, indentChars = 10)))
        assertEquals(LeafletMark.INVALID, h.lastMark)
        assertNull(h.state.style)
    }

    @Test
    fun `empty content lands empty`() {
        val h = ReadingleafletHost()
        h.dispatch(LeafletEvent.ApplyStyle(style()))
        h.dispatch(LeafletEvent.FillContent(emptyList()))
        assertEquals(LeafletStage.Empty, h.stage)
        assertEquals(0, h.stats.pageCount)
        assertEquals(0, h.stats.tailLineTotal)
    }

    @Test
    fun `missing content lands failed`() {
        val h = ReadingleafletHost()
        h.dispatch(LeafletEvent.ContentMissing("正文装载失败"))
        assertEquals(LeafletStage.Failed, h.stage)
        assertEquals("正文装载失败", h.reason)
    }

    @Test
    fun `reset clears style and pages`() {
        val h = hostWith("甲", style = style())
        h.dispatch(LeafletEvent.Reset)
        assertEquals(LeafletStage.Empty, h.stage)
        assertTrue(h.state.pages.isEmpty())
        assertNull(h.state.style)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = ReadingleafletHost()
        h.dispatch(LeafletEvent.ApplyStyle(style()))
        h.dispatch(LeafletEvent.FillContent(listOf("甲")))
        assertEquals(2, h.stats.eventTotal)
    }

    // 边界：合法版式应用后快照回读版式参数。
    @Test
    fun `applied style is read back on state`() {
        val h = ReadingleafletHost()
        h.dispatch(LeafletEvent.ApplyStyle(style(charsPerLine = 10, linesPerPage = 5)))
        assertEquals(10, h.state.style!!.charsPerLine)
        assertEquals(5, h.state.style!!.linesPerPage)
    }
}
