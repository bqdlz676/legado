package io.legado.app.core.host.readingquires

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 折帖切分单测：断言均为具体值，覆盖正例 / 边界 / 非法三类。 */
class ReadingquiresHostTest {

    private fun p(id: String, text: String): QuiresParagraph = QuiresParagraph(id, text)

    private fun hostWith(vararg paragraphs: QuiresParagraph, capacity: Int): ReadingquiresHost {
        val h = ReadingquiresHost()
        h.dispatch(QuiresEvent.LoadChapter(paragraphs.toList(), capacity))
        return h
    }

    @Test
    fun `positive two short paragraphs fit one quire`() {
        val h = hostWith(p("a", "甲乙"), p("b", "丙丁"), capacity = 4)
        assertEquals(1, h.state.quires.size)
        val q = h.state.quires.first()
        assertEquals(0, q.startOffset)
        assertEquals(4, q.endOffset)
        assertEquals(2, q.paragraphCount)
        assertEquals(4, q.charCount)
        assertEquals(QuiresStage.Ready, h.stage)
    }

    @Test
    fun `positive overflow splits into contiguous quires`() {
        val h = hostWith(p("a", "甲乙丙"), p("b", "丁戊"), capacity = 3)
        assertEquals(2, h.state.quires.size)
        assertEquals(0, h.state.quires[0].startOffset)
        assertEquals(3, h.state.quires[0].endOffset)
        assertEquals(3, h.state.quires[1].startOffset)
        assertEquals(5, h.state.quires[1].endOffset)
        assertEquals(5, h.state.totalChars)
    }

    @Test
    fun `positive mark break flips flag on target quire`() {
        val h = hostWith(p("a", "甲乙"), p("b", "丙丁"), capacity = 2)
        h.dispatch(QuiresEvent.MarkBreak(0))
        assertTrue(h.state.quires[0].brokenAcrossPage)
        assertFalse(h.state.quires[1].brokenAcrossPage)
    }

    @Test
    fun `boundary capacity equals paragraph length stays one quire`() {
        val h = hostWith(p("a", "甲乙丙"), capacity = 3)
        assertEquals(1, h.state.quires.size)
        assertEquals(3, h.state.quires.first().charCount)
        assertEquals(0, h.stats.overflowCount)
    }

    @Test
    fun `boundary oversized paragraph becomes broken degraded quire`() {
        val h = hostWith(p("a", "甲乙丙丁戊"), capacity = 3)
        assertEquals(1, h.state.quires.size)
        assertTrue(h.state.quires.first().brokenAcrossPage)
        assertEquals(QuiresStage.Degraded, h.stage)
        assertEquals(1, h.stats.overflowCount)
    }

    @Test
    fun `boundary empty paragraph counts slot but zero chars`() {
        val h = hostWith(p("a", "甲乙"), p("b", ""), capacity = 4)
        assertEquals(1, h.state.quires.size)
        assertEquals(2, h.state.quires.first().paragraphCount)
        assertEquals(2, h.state.quires.first().charCount)
    }

    @Test
    fun `boundary empty chapter lands empty`() {
        val h = ReadingquiresHost()
        h.dispatch(QuiresEvent.LoadChapter(emptyList(), charsPerQuire = 4))
        assertEquals(QuiresStage.Empty, h.stage)
        assertTrue(h.state.quires.isEmpty())
        assertEquals(0, h.state.totalChars)
    }

    @Test
    fun `illegal non positive capacity fails`() {
        val h = ReadingquiresHost()
        h.dispatch(QuiresEvent.LoadChapter(listOf(p("a", "甲乙")), charsPerQuire = 0))
        assertEquals(QuiresStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.quires.isEmpty())
    }

    @Test
    fun `illegal mark break out of range keeps state`() {
        val h = hostWith(p("a", "甲乙"), capacity = 2)
        h.dispatch(QuiresEvent.MarkBreak(7))
        assertEquals(QuiresMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertFalse(h.state.quires.first().brokenAcrossPage)
    }

    @Test
    fun `missing chapter lands failed`() {
        val h = ReadingquiresHost()
        h.dispatch(QuiresEvent.ChapterMissing("章节正文拉取失败"))
        assertEquals(QuiresStage.Failed, h.stage)
        assertEquals("章节正文拉取失败", h.reason)
    }

    @Test
    fun `reset clears quires and returns empty`() {
        val h = hostWith(p("a", "甲乙"), p("b", "丙丁"), capacity = 2)
        h.dispatch(QuiresEvent.Reset)
        assertEquals(QuiresStage.Empty, h.stage)
        assertTrue(h.state.quires.isEmpty())
        assertEquals(0, h.state.totalChars)
    }

    @Test
    fun `reset retains invalid overflow quire counters`() {
        val h = hostWith(p("a", "甲乙丙丁戊"), capacity = 3)
        h.dispatch(QuiresEvent.MarkBreak(7))
        h.dispatch(QuiresEvent.Reset)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.overflowCount)
        assertEquals(1, h.stats.quireCount)
        assertTrue(h.state.quires.isEmpty())
    }

    @Test
    fun `mixed batch tallies event invalid overflow quire`() {
        val h = ReadingquiresHost()
        h.dispatch(QuiresEvent.LoadChapter(listOf(p("a", "甲乙"), p("b", "丙丁")), 4))
        h.dispatch(QuiresEvent.LoadChapter(listOf(p("a", "甲乙丙丁戊")), 3))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["overflowCount"])
        assertEquals(1, snap["quireCount"])
    }

    @Test
    fun `negative mark break index rejected as invalid`() {
        val h = hostWith(p("a", "甲乙"), capacity = 2)
        h.dispatch(QuiresEvent.MarkBreak(-1))
        assertEquals(QuiresMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `mark break on empty host rejected as invalid`() {
        val h = ReadingquiresHost()
        h.dispatch(QuiresEvent.MarkBreak(0))
        assertEquals(QuiresStage.Empty, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed non positive capacity recovers on later valid load`() {
        val h = ReadingquiresHost()
        h.dispatch(QuiresEvent.LoadChapter(listOf(p("a", "甲乙")), 0))
        h.dispatch(QuiresEvent.LoadChapter(listOf(p("a", "甲乙"), p("b", "丙丁")), 4))
        assertEquals(QuiresStage.Ready, h.stage)
        assertEquals(1, h.state.quires.size)
    }
}
