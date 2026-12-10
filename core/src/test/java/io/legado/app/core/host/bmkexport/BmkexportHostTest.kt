package io.legado.app.core.host.bmkexport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书签导出单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BmkexportHostTest {

    private fun host() = BmkexportHost()

    private fun bm(chapter: Int, offset: Int, title: String) =
        BmkexportBookmark(chapterIndex = chapter, offset = offset, title = title)

    @Test
    fun `initial state is empty with placeholder result`() {
        val h = host()
        assertEquals(BmkexportHostState.Empty, h.hostState)
        assertEquals(0, h.state.latest.lineCount)
        assertEquals("", h.state.latest.text)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `single valid bookmark exports one assembled line`() {
        val h = host()
        h.dispatch(BmkexportEvent.Export(listOf(bm(0, 12, "第一章 启程")), 100L))
        assertEquals(BmkexportHostState.Ready, h.hostState)
        assertEquals(1, h.state.latest.lineCount)
        assertEquals("0|12|第一章 启程", h.state.latest.text)
        assertEquals(1, h.state.lines().size)
        assertEquals(0, h.state.latest.lines[0].chapterIndex)
        assertEquals(12, h.state.latest.lines[0].offset)
        assertEquals("第一章 启程", h.state.latest.lines[0].title)
    }

    @Test
    fun `line count equals valid bookmark count`() {
        val h = host()
        h.dispatch(
            BmkexportEvent.Export(
                listOf(bm(0, 1, "甲"), bm(2, 30, "乙"), bm(5, 9, "丙")),
                200L,
            ),
        )
        assertEquals(3, h.state.latest.lineCount)
        assertEquals(3, h.stats.exportedCount)
    }

    @Test
    fun `max line length is longest raw line`() {
        val h = host()
        h.dispatch(
            BmkexportEvent.Export(
                listOf(bm(0, 1, "短"), bm(1, 22, "一段长得多的章节标题文字")),
                300L,
            ),
        )
        val shortLine = "0|1|短"
        val longLine = "1|22|一段长得多的章节标题文字"
        assertEquals(longLine.length, h.state.latest.maxLineLength)
        assertEquals(shortLine.length, h.state.latest.lines[0].length)
        assertEquals(longLine.length, h.state.latest.lines[1].length)
    }

    @Test
    fun `negative chapter index is dropped and counted invalid`() {
        val h = host()
        h.dispatch(BmkexportEvent.Export(listOf(bm(-1, 5, "标题")), 400L))
        assertEquals(BmkexportHostState.Failed, h.hostState)
        assertEquals(0, h.state.latest.lineCount)
        assertEquals(1, h.state.latest.droppedCount)
        assertEquals(1, h.state.latest.invalidCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative offset is dropped and counted invalid`() {
        val h = host()
        h.dispatch(BmkexportEvent.Export(listOf(bm(3, -9, "标题")), 500L))
        assertEquals(1, h.state.latest.droppedCount)
        assertEquals(1, h.state.latest.invalidCount)
        assertEquals(0, h.state.latest.lineCount)
    }

    @Test
    fun `blank title is dropped but not marked invalid`() {
        val h = host()
        h.dispatch(BmkexportEvent.Export(listOf(bm(1, 4, "   ")), 600L))
        assertEquals(1, h.state.latest.droppedCount)
        assertEquals(0, h.state.latest.invalidCount)
        assertEquals(0, h.state.latest.lineCount)
    }

    @Test
    fun `empty list lands in empty state`() {
        val h = host()
        h.dispatch(BmkexportEvent.Export(emptyList(), 700L))
        assertEquals(BmkexportHostState.Empty, h.hostState)
        assertEquals(1, h.stats.emptyInputCount)
        assertEquals("", h.state.latest.text)
    }

    @Test
    fun `pipe inside title is rewritten to fullwidth delimiter`() {
        val h = host()
        h.dispatch(BmkexportEvent.Export(listOf(bm(0, 1, "a|b")), 800L))
        assertEquals("0|1|a／b", h.state.latest.text)
        assertEquals("a／b", h.state.latest.lines[0].title)
    }

    @Test
    fun `line break inside title is replaced by space`() {
        val h = host()
        h.dispatch(BmkexportEvent.Export(listOf(bm(0, 1, "x\ny")), 900L))
        assertEquals("0|1|x y", h.state.latest.text)
    }

    @Test
    fun `overlong title is truncated to max title chars`() {
        val h = host()
        val longTitle = "测".repeat(BmkexportHost.MAX_TITLE_CHARS + 10)
        h.dispatch(BmkexportEvent.Export(listOf(bm(2, 7, longTitle)), 1000L))
        assertEquals(BmkexportHost.MAX_TITLE_CHARS, h.state.latest.lines[0].title.length)
        assertFalse(h.state.latest.text.endsWith("测".repeat(11)))
    }

    @Test
    fun `partial invalid bookmarks degrade but keep valid lines`() {
        val h = host()
        h.dispatch(
            BmkexportEvent.Export(
                listOf(bm(0, 1, "有效"), bm(-2, 3, "坏章节"), bm(1, -4, "坏偏移")),
                1100L,
            ),
        )
        assertEquals(BmkexportHostState.Degraded, h.hostState)
        assertEquals(1, h.state.latest.lineCount)
        assertEquals(2, h.state.latest.droppedCount)
        assertEquals(2, h.stats.droppedCount)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        h.dispatch(BmkexportEvent.Export(listOf(bm(0, 1, "甲")), 1200L))
        h.dispatch(BmkexportEvent.Export(listOf(bm(-1, 1, "乙")), 1300L))
        h.dispatch(BmkexportEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.exportedCount)
        assertEquals(1, h.stats.resetCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(BmkexportEvent.Export(listOf(bm(0, 1, "甲")), 1400L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["exportedCount"])
        assertEquals(0, snap["droppedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyInputCount"])
        assertEquals(0, snap["resetCount"])
    }

    // 手算：字段非法判定为 `chapterIndex < 0 || offset < 0`，0 不小于零，含边界；
    // 标题非空白，落 Ready，单行拼装为 "0|0|零位书签"。
    @Test
    fun `章节下标与偏移恰为零仍判有效`() {
        val h = host()
        h.dispatch(BmkexportEvent.Export(listOf(bm(0, 0, "零位书签")), 100L))
        assertEquals(BmkexportHostState.Ready, h.hostState)
        assertEquals(1, h.state.latest.lineCount)
        assertEquals("0|0|零位书签", h.state.latest.text)
    }

    // 手算：截断判定为 `out.length > MAX_TITLE_CHARS(120)`，等于 120 不截断；
    // 标题恰一百二十字，落盘标题长度仍为 120。
    @Test
    fun `标题恰为一百二十字不截断`() {
        val h = host()
        val title = "测".repeat(BmkexportHost.MAX_TITLE_CHARS)
        h.dispatch(BmkexportEvent.Export(listOf(bm(0, 1, title)), 200L))
        assertEquals(BmkexportHost.MAX_TITLE_CHARS, h.state.latest.lines[0].title.length)
    }

    private fun BmkexportState.lines() = latest.lines
}
