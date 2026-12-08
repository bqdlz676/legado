package io.legado.app.core.host.readingcolophon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 尾记摘要单测：断言均为具体值，覆盖正例 / 边界 / 非法三类。 */
class ReadingcolophonHostTest {

    private fun record(
        h: ReadingcolophonHost,
        chapter: Int,
        quire: Int,
        page: Int,
        chars: Int,
    ) {
        h.dispatch(ColophonEvent.Record(ColophonEntry(chapter, quire, page, chars)))
    }

    @Test
    fun `positive single entry mirrors totals`() {
        val h = ReadingcolophonHost()
        record(h, chapter = 0, quire = 3, page = 6, chars = 120)
        assertEquals(ColophonStage.Ready, h.stage)
        assertEquals(3, h.state.totalQuire)
        assertEquals(6, h.state.totalPage)
        assertEquals(120, h.state.totalChars)
        assertEquals(1, h.state.totalChapter)
    }

    @Test
    fun `positive two entries same chapter count one chapter`() {
        val h = ReadingcolophonHost()
        record(h, 0, 2, 3, 60)
        record(h, 0, 2, 3, 60)
        assertEquals(1, h.state.totalChapter)
        assertEquals(4, h.state.totalQuire)
        assertEquals(6, h.state.totalPage)
    }

    @Test
    fun `positive two entries different chapters count two`() {
        val h = ReadingcolophonHost()
        record(h, 0, 1, 2, 40)
        record(h, 1, 1, 2, 40)
        assertEquals(2, h.state.totalChapter)
        assertEquals(80, h.state.totalChars)
    }

    @Test
    fun `positive average chars per page uses integer division`() {
        val h = ReadingcolophonHost()
        record(h, 0, quire = 2, page = 4, chars = 21)
        assertEquals(5, h.state.avgCharsPerPage)
    }

    @Test
    fun `boundary zero page keeps average zero`() {
        val h = ReadingcolophonHost()
        record(h, 0, quire = 1, page = 0, chars = 30)
        assertEquals(0, h.state.avgCharsPerPage)
        assertEquals(30, h.state.totalChars)
    }

    @Test
    fun `illegal negative page count discarded untouched totals`() {
        val h = ReadingcolophonHost()
        record(h, 0, quire = 1, page = -1, chars = 20)
        assertEquals(ColophonMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.discardedCount)
        assertEquals(0, h.state.totalPage)
        assertEquals(0, h.state.totalChars)
    }

    @Test
    fun `finish stamps finished at milliseconds`() {
        val h = ReadingcolophonHost()
        record(h, 0, 1, 2, 40)
        h.dispatch(ColophonEvent.Finish(nowMs = 42_000L))
        assertEquals(42_000L, h.state.finishedAtMs)
        assertEquals(1, h.stats.finishCount)
    }

    @Test
    fun `finish with empty entries lands empty`() {
        val h = ReadingcolophonHost()
        h.dispatch(ColophonEvent.Finish(nowMs = 7L))
        assertEquals(ColophonStage.Empty, h.stage)
        assertEquals(7L, h.state.finishedAtMs)
    }

    @Test
    fun `missing entry lands failed`() {
        val h = ReadingcolophonHost()
        h.dispatch(ColophonEvent.EntryMissing("尾记不可用"))
        assertEquals(ColophonStage.Failed, h.stage)
        assertEquals("尾记不可用", h.reason)
    }

    @Test
    fun `reset clears entries and totals`() {
        val h = ReadingcolophonHost()
        record(h, 0, 1, 2, 40)
        h.dispatch(ColophonEvent.Reset)
        assertEquals(ColophonStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.totalChars)
        assertEquals(0, h.state.avgCharsPerPage)
    }

    @Test
    fun `multiple entries sum quire page chars`() {
        val h = ReadingcolophonHost()
        record(h, 0, 2, 4, 80)
        record(h, 1, 3, 5, 110)
        assertEquals(5, h.state.totalQuire)
        assertEquals(9, h.state.totalPage)
        assertEquals(190, h.state.totalChars)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcolophonHost()
        record(h, 0, 2, 4, 80)
        record(h, 1, 3, 5, 110)
        h.dispatch(ColophonEvent.Finish(nowMs = 9_000L))
        assertEquals(3, h.stats.eventTotal)
    }

    // 统计键回读：两条不同章记录，entryCount=2、chapterCount=2。
    @Test
    fun `entry count and chapter count snapshot`() {
        val h = ReadingcolophonHost()
        record(h, 0, 1, 2, 40)
        record(h, 1, 1, 2, 40)
        assertEquals(2, h.stats.entryCount)
        assertEquals(2, h.stats.chapterCount)
    }
}
