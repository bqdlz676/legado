package io.legado.app.core.host.bmkimport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书签导入单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BmkimportHostTest {

    private fun host() = BmkimportHost()

    @Test
    fun `initial state is empty with placeholder result`() {
        val h = host()
        assertEquals(BmkimportHostState.Empty, h.hostState)
        assertEquals(0, h.state.latest.goodLineCount)
        assertTrue(h.state.latest.entries.isEmpty())
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `single good line parses entry fields and source line`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("0|12|第一章 启程", 100L))
        assertEquals(BmkimportHostState.Ready, h.hostState)
        assertEquals(1, h.state.latest.goodLineCount)
        val entry = h.state.latest.entries[0]
        assertEquals(0, entry.chapterIndex)
        assertEquals(12, entry.offset)
        assertEquals("第一章 启程", entry.title)
        assertEquals(1, entry.sourceLine)
    }

    @Test
    fun `empty text lands in empty state`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("", 300L))
        assertEquals(BmkimportHostState.Empty, h.hostState)
        assertEquals(1, h.stats.emptyInputCount)
        assertTrue(h.state.latest.entries.isEmpty())
    }

    @Test
    fun `blank line counts as empty line not bad line`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("   \n0|1|甲", 400L))
        assertEquals(1, h.state.latest.emptyLineCount)
        assertEquals(0, h.state.latest.badLineCount)
        assertEquals(1, h.state.latest.goodLineCount)
        assertEquals(BmkimportReason.EMPTY_LINE, h.state.latest.issues[0].reason)
    }

    @Test
    fun `wrong segment count is rejected`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("0|1|标题|多余段", 500L))
        assertEquals(1, h.state.latest.badLineCount)
        assertEquals(BmkimportReason.SEGMENT_COUNT, h.state.latest.issues[0].reason)
        assertEquals("import.segment-count", h.state.latest.issues[0].reasonKey)
    }

    @Test
    fun `non numeric chapter is rejected`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("ab|1|标题", 600L))
        assertEquals(BmkimportReason.CHAPTER_NOT_NUMBER, h.state.latest.issues[0].reason)
        assertEquals("import.chapter-not-number", h.state.latest.issues[0].reasonKey)
    }

    @Test
    fun `negative chapter is rejected`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("-3|1|标题", 700L))
        assertEquals(BmkimportReason.CHAPTER_NEGATIVE, h.state.latest.issues[0].reason)
    }

    @Test
    fun `non numeric offset is rejected`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("0|abc|标题", 800L))
        assertEquals(BmkimportReason.OFFSET_NOT_NUMBER, h.state.latest.issues[0].reason)
        assertEquals("import.offset-not-number", h.state.latest.issues[0].reasonKey)
    }

    @Test
    fun `negative offset is rejected`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("0|-7|标题", 900L))
        assertEquals(BmkimportReason.OFFSET_NEGATIVE, h.state.latest.issues[0].reason)
    }

    @Test
    fun `blank title is rejected`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("0|1|   ", 1000L))
        assertEquals(BmkimportReason.TITLE_BLANK, h.state.latest.issues[0].reason)
        assertEquals("import.title-blank", h.state.latest.issues[0].reasonKey)
    }

    @Test
    fun `mixed good and bad lines degrade with split counters`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("0|1|甲\n1|x|坏偏移\n2|3|乙", 1100L))
        assertEquals(BmkimportHostState.Degraded, h.hostState)
        assertEquals(2, h.state.latest.goodLineCount)
        assertEquals(1, h.state.latest.badLineCount)
        assertEquals(1, h.stats.badCount)
    }

    @Test
    fun `all bad lines land in failed state`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("x|1|甲\n0|-2|乙", 1200L))
        assertEquals(BmkimportHostState.Failed, h.hostState)
        assertEquals(0, h.state.latest.goodLineCount)
        assertEquals(2, h.state.latest.badLineCount)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("0|1|甲", 1500L))
        h.dispatch(BmkimportEvent.Parse("bad", 1600L))
        h.dispatch(BmkimportEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.badCount)
        assertEquals(1, h.stats.resetCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("0|1|甲", 1700L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["parsedCount"])
        assertEquals(0, snap["badCount"])
        assertEquals(0, snap["emptyLineCount"])
        assertEquals(0, snap["emptyInputCount"])
        assertEquals(0, snap["resetCount"])
    }

    // 手算：负号判定以 `-` 前缀为准，纯数字 0 不命中负值；章节 0、偏移 0 均合法，
    // 三段齐备落 Ready，条目回写 chapterIndex=0、offset=0。
    @Test
    fun `章节偏移恰为零解析为合法条目`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("0|0|零位标题", 200L))
        assertEquals(BmkimportHostState.Ready, h.hostState)
        assertEquals(1, h.state.latest.goodLineCount)
        val entry = h.state.latest.entries[0]
        assertEquals(0, entry.chapterIndex)
        assertEquals(0, entry.offset)
    }

    // 手算：紧邻界外第一值 -1 命中负号前缀；章节 -1 判 CHAPTER_NEGATIVE，偏移 -1 判 OFFSET_NEGATIVE。
    @Test
    fun `负一章节与偏移分别判负`() {
        val h = host()
        h.dispatch(BmkimportEvent.Parse("-1|1|标题\n0|-1|标题", 210L))
        assertEquals(BmkimportReason.CHAPTER_NEGATIVE, h.state.latest.issues[0].reason)
        assertEquals(BmkimportReason.OFFSET_NEGATIVE, h.state.latest.issues[1].reason)
    }

    @Test
    fun `lastHint 覆盖全好混杂全空全坏空文本五态`() {
        val ready = host()
        ready.dispatch(BmkimportEvent.Parse("0|1|甲", 1800L))
        assertEquals("import.ok", ready.lastHint)

        val partial = host()
        partial.dispatch(BmkimportEvent.Parse("0|1|甲\n1|x|坏", 1801L))
        assertEquals("import.partial-bad", partial.lastHint)

        val allEmpty = host()
        allEmpty.dispatch(BmkimportEvent.Parse("   \n  ", 1802L))
        assertEquals("import.all-empty", allEmpty.lastHint)

        val allBad = host()
        allBad.dispatch(BmkimportEvent.Parse("x|1|甲\n0|-2|乙", 1803L))
        assertEquals("import.all-bad", allBad.lastHint)

        val emptyText = host()
        emptyText.dispatch(BmkimportEvent.Parse("", 1804L))
        assertEquals("import.empty-text", emptyText.lastHint)
    }

}
