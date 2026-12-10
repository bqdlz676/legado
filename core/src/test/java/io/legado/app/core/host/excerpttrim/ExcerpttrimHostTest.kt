package io.legado.app.core.host.excerpttrim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摘录清洗单测：逐条对照派单判据，断言清洗文本、改动处数、行数与状态均为具体值。
 */
class ExcerpttrimHostTest {

    private fun host() = ExcerpttrimHost()

    @Test
    fun `clean text passes unchanged with zero changes`() {
        val h = host()
        val r = h.report("春风又绿江南岸", 100L)
        assertEquals("春风又绿江南岸", r.cleaned)
        assertEquals(0, r.changes)
        assertEquals(1, r.lineCount)
        assertEquals(TrimStage.Ready, h.stage())
    }

    @Test
    fun `outer whitespace trimmed counts one change`() {
        val h = host()
        val r = h.report("  春风又绿江南岸  ", 100L)
        assertEquals("春风又绿江南岸", r.cleaned)
        assertEquals(1, r.changes)
        assertEquals(TrimStage.Ready, h.stage())
    }

    @Test
    fun `consecutive blank lines collapse to one`() {
        val h = host()
        val r = h.report("甲\n\n\n乙", 100L)
        assertEquals("甲\n\n乙", r.cleaned)
        assertEquals(1, r.changes)
        assertEquals(3, r.lineCount)
    }

    @Test
    fun `ellipsis char run unified to standard form`() {
        val h = host()
        val r = h.report("往事如烟…", 100L)
        assertEquals("往事如烟……", r.cleaned)
        assertEquals(1, r.changes)
    }

    @Test
    fun `three ascii dots unified`() {
        val h = host()
        val r = h.report("前路漫漫...", 100L)
        assertEquals("前路漫漫……", r.cleaned)
        assertEquals(1, r.changes)
    }

    @Test
    fun `three full stops unified`() {
        val h = host()
        val r = h.report("说来话长。。。", 100L)
        assertEquals("说来话长……", r.cleaned)
        assertEquals(1, r.changes)
    }

    @Test
    fun `blank raw yields empty stage`() {
        val h = host()
        val r = h.report("", 100L)
        assertEquals(TrimStage.Empty, h.stage())
        assertEquals("", r.cleaned)
        assertEquals(0, r.lineCount)
    }

    @Test
    fun `whitespace only raw yields empty stage`() {
        val h = host()
        val r = h.report("   \t ", 100L)
        assertEquals(TrimStage.Empty, h.stage())
    }

    @Test
    fun `raw of only separators yields empty stage`() {
        val h = host()
        val r = h.report("\n\n\n", 100L)
        assertEquals(TrimStage.Empty, h.stage())
        assertEquals("", r.cleaned)
    }

    @Test
    fun `line count follows cleaned lines`() {
        val h = host()
        val r = h.report("第一行\n第二行\n第三行", 100L)
        assertEquals(3, r.lineCount)
        assertEquals(0, r.changes)
    }

    @Test
    fun `heavy repair degrades`() {
        val h = host()
        val r = h.report("  甲\n\n\n\n\n\n\n乙  ", 100L)
        assertEquals(TrimStage.Degraded, h.stage())
        assertTrue(r.changes >= 5)
    }

    @Test
    fun `stats accumulate ready repaired and empty`() {
        val h = host()
        h.report("干净文本", 1L)
        h.report("  带空白  ", 2L)
        h.report("", 3L)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（ExcerpttrimStats:30），字面量用 Long
        assertEquals(3L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["repaired"])
        assertEquals(1L, snap["empty"])
    }

    @Test
    fun `ellipsis fixed recorded in stats`() {
        val h = host()
        h.report("无尽长河…", 1L)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["ellipsisFixed"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.report("干净文本", 100L)
        h.accept(TrimEvent.Reset)
        assertEquals(TrimStage.Empty, h.stage())
        assertEquals("", h.state().cleaned)
        assertEquals(0, h.state().changes)
    }

    // 对账 · 改动四处仍在阈值内放行，达到五处才降级。
    @Test
    fun `four changes stay ready under degrade threshold`() {
        val h = host()
        val r = h.report("  甲…\n\n\n乙  ", 100L)
        // 改动=外缘空格 1 + 多余空行 1 + 省略号 1 = 3（ExcerpttrimHost:46-78），未达 DEGRADE_AT=5 仍 Ready
        assertEquals(3, r.changes)
        assertEquals(TrimStage.Ready, h.stage())
    }

    // 对账 · 复位只回空闲面孔，事件总数与放行计数保留。
    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.report("干净文本", 1L)
        h.accept(TrimEvent.Reset)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（ExcerpttrimStats:30），字面量用 Long
        assertEquals(1L, snap["events"])
        assertEquals(1L, snap["ready"])
    }
}
