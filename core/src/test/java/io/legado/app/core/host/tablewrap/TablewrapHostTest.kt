package io.legado.app.core.host.tablewrap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** tablewrap 单元格断行纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class TablewrapHostTest {

    @Test
    fun `pure half width fits one line`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abcd", 4, 3, 1000L))
        val cell = h.state.entries.first()
        assertEquals(1, cell.lineCount)
        assertEquals("abcd", cell.lines.first().text)
        assertEquals(TablewrapStage.Ready, h.stage)
    }

    @Test
    fun `full width wraps by two units per char`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("你好世界", 4, 3, 1000L))
        val cell = h.state.entries.first()
        assertEquals(2, cell.lineCount)
        assertEquals("你好", cell.lines[0].text)
        assertEquals("世界", cell.lines[1].text)
    }

    @Test
    fun `half width letter one unit each`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abcdef", 4, 3, 1000L))
        val cell = h.state.entries.first()
        assertEquals(2, cell.lineCount)
        assertEquals("abcd", cell.lines[0].text)
        assertEquals("ef", cell.lines[1].text)
    }

    @Test
    fun `mixed half and full wraps`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("a中b文", 3, 3, 1000L))
        val cell = h.state.entries.first()
        assertEquals(2, cell.lineCount)
        assertEquals("a中", cell.lines[0].text)
        assertEquals("b文", cell.lines[1].text)
    }

    @Test
    fun `line count matches wrapped lines`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("一二三四五六", 4, 5, 1000L))
        val cell = h.state.entries.first()
        assertEquals(cell.lines.size, cell.lineCount)
        assertEquals(3, cell.lineCount)
    }

    @Test
    fun `exact width fill keeps single line`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abcd", 4, 3, 1000L))
        assertEquals(1, h.state.entries.first().lineCount)
        assertEquals(4, h.state.entries.first().lines.first().units)
    }

    @Test
    fun `over max lines truncates and degrades`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abcdefgh", 2, 2, 1000L))
        val cell = h.state.entries.first()
        assertTrue(cell.truncated)
        assertEquals(4, cell.lineCount)
        assertEquals(TablewrapStage.Degraded, h.stage)
        assertEquals(TablewrapMark.TRUNCATED, h.lastMark)
        assertEquals(1, h.stats.truncatedCount)
    }

    @Test
    fun `empty text lands empty`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("", 4, 3, 1000L))
        assertEquals(TablewrapStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `zero column units fails`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abc", 0, 3, 1000L))
        assertEquals(TablewrapStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative max lines fails`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abc", 4, -1, 1000L))
        assertEquals(TablewrapStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `single full width char wider than column still placed`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("中", 1, 1, 1000L))
        val cell = h.state.entries.first()
        assertEquals(1, cell.lineCount)
        assertEquals("中", cell.lines.first().text)
        assertEquals(TablewrapStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abcdef", 4, 3, 1000L))
        h.dispatch(TablewrapEvent.Reset)
        assertEquals(TablewrapStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `rejected after failed stage keeps counting rejections`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abc", 0, 3, 1000L))
        h.dispatch(TablewrapEvent.Wrap("abc", 4, 3, 1000L))
        assertEquals(TablewrapStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(TablewrapMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot records wrap and truncated counters`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abcdefgh", 2, 2, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["wrapCount"])
        assertEquals(1, snap["truncatedCount"])
        assertTrue(TablewrapStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `reset retains accumulated wrap success counters`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abcdef", 4, 3, 1000L))
        h.dispatch(TablewrapEvent.Reset)
        assertEquals(TablewrapStage.Empty, h.stage)
        // eventTotal 每条事件 +1（含 Reset），Wrap 与 Reset 共 2；计数复位不清。
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.wrapCount)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `failed stage rejected wrap does not grow success`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abc", 0, 3, 1000L))
        h.dispatch(TablewrapEvent.Wrap("abc", 4, 3, 1000L))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `empty text counts success without wrap truncated`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("", 4, 3, 1000L))
        assertEquals(1, h.stats.successCount)
        assertEquals(0, h.stats.wrapCount)
        assertEquals(0, h.stats.truncatedCount)
    }

    @Test
    fun `mixed batch tally matches wraps`() {
        val h = TablewrapHost()
        h.dispatch(TablewrapEvent.Wrap("abcdefgh", 2, 2, 1000L))
        h.dispatch(TablewrapEvent.Wrap("abcd", 4, 3, 2000L))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.wrapCount)
        assertEquals(1, h.stats.truncatedCount)
        assertEquals(2, h.stats.successCount)
    }
}
