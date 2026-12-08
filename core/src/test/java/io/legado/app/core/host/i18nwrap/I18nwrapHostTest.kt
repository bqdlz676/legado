package io.legado.app.core.host.i18nwrap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** i18nwrap 断行包装纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class I18nwrapHostTest {

    @Test
    fun `short cjk stays one line`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("文言", 10), 1000L))
        assertEquals(WrapStage.Ready, h.stage)
        assertEquals(1, h.state.lines.size)
        assertEquals(4, h.state.lines.first().width)
    }

    @Test
    fun `long cjk breaks at every character`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("一二三四五六七八九十", 4), 1000L))
        assertEquals(5, h.state.lines.size)
        assertEquals("一二", h.state.lines[0].text)
        assertEquals("三四", h.state.lines[1].text)
        assertEquals(4, h.state.lines[0].width)
    }

    @Test
    fun `western word is not split inside`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("hello world", 5), 1000L))
        // 宽 5：hello 满行后，空格随满行新开一行（Host.kt:147-150），world 再占一行 → 3 行；词未被拆
        assertEquals(3, h.state.lines.size)
        assertEquals("hello", h.state.lines[0].text)
        assertEquals(" ", h.state.lines[1].text)
        assertEquals("world", h.state.lines[2].text)
    }

    @Test
    fun `mixed cjk and western fills by width`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("中文ab", 4), 1000L))
        assertEquals(2, h.state.lines.size)
        assertEquals("中文", h.state.lines[0].text)
        assertEquals("ab", h.state.lines[1].text)
    }

    @Test
    fun `closing punctuation stays with previous line`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("你好，世界", 4), 1000L))
        assertTrue(h.state.lines[0].text.endsWith("，"))
        assertTrue(h.state.lines.none { it.text.startsWith("，") })
    }

    @Test
    fun `opening punctuation does not end a line`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("你「好」世界", 4), 1000L))
        assertTrue(h.state.lines.none { it.text.endsWith("「") })
        assertTrue(h.state.lines.any { it.text.startsWith("「") })
    }

    @Test
    fun `overlong western word owns a line and degrades`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("supercalifragilistic", 6), 1000L))
        assertEquals(WrapStage.Degraded, h.stage)
        assertEquals(1, h.stats.overflowCount)
        assertEquals(1, h.state.lines.size)
        assertEquals(20, h.state.lines.first().width)
    }

    @Test
    fun `blank text lands empty`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("   ", 8), 1000L))
        assertEquals(WrapStage.Empty, h.stage)
        assertTrue(h.state.lines.isEmpty())
    }

    @Test
    fun `zero width fails`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("abc", 0), 1000L))
        assertEquals(WrapStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative width fails`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("abc", -3), 1000L))
        assertEquals(WrapStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `line index and width concrete after wrap`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("甲乙丙丁戊己", 4), 1000L))
        assertEquals(0, h.state.lines[0].index)
        assertEquals(1, h.state.lines[1].index)
        assertEquals(4, h.state.lines[2].width)
    }

    @Test
    fun `reset returns to empty and keeps stats`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("一二三四", 4), 1000L))
        h.dispatch(I18nwrapEvent.Reset)
        assertEquals(WrapStage.Empty, h.stage)
        assertEquals(0L, h.state.nowMs)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("一二三四五六", 4), 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["wrappedCount"])
        assertEquals(3, snap["lineTotal"])
        assertTrue(WrapStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed stage rejects later wrap`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("abc", 0), 1000L))
        val before = h.stats.rejectedCount
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("甲乙", 4), 2000L))
        assertEquals(WrapStage.Failed, h.stage)
        assertEquals(WrapMark.FAILED, h.lastMark)
        assertEquals(before + 1, h.stats.rejectedCount)
        assertEquals(1000L, h.state.nowMs)
    }

    @Test
    fun `blank text then wrap recovers ready`() {
        val h = I18nwrapHost()
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("   ", 8), 1000L))
        h.dispatch(I18nwrapEvent.Wrap(WrapRequest("甲乙", 4), 2000L))
        assertEquals(WrapStage.Ready, h.stage)
        assertEquals(1, h.state.lines.size)
        assertEquals(2000L, h.state.nowMs)
    }
}
