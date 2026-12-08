package io.legado.app.core.host.pageblankx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 空态探测单测：断言均为具体值——改坏行为即变红。 */
class PageblankxHostTest {

    private fun host() = PageblankxHost()

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(BlankStage.Empty, h.stage)
        assertFalse(h.state.isBlank)
    }

    @Test
    fun `normal reading state resolves ready`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("卷一", 2, 5, 1000L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.fallback)
    }

    @Test
    fun `blank chapter name gives untitled copy`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("", 2, 5, 1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.CHAPTER_UNTITLED, h.state.kind)
        assertEquals("blank.chapter.untitled", h.state.copyKey)
        assertEquals("未命名章节", h.state.fallback)
        assertEquals("等待章节目录回填", h.state.suggestion)
    }

    @Test
    fun `unknown page gives dash fallback`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("卷一", -1, 5, 1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.PAGE_UNKNOWN, h.state.kind)
        assertEquals("blank.page.unknown", h.state.copyKey)
        assertEquals("—", h.state.fallback)
        assertEquals("页码待排版回填", h.state.suggestion)
    }

    @Test
    fun `zero total pages gives zero zero fallback`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("卷一", 0, 0, 1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.TOTAL_ZERO, h.state.kind)
        assertEquals("blank.total.zero", h.state.copyKey)
        assertEquals("0 / 0", h.state.fallback)
        assertEquals("本章尚未分页", h.state.suggestion)
    }

    @Test
    fun `chapter blank and total zero degrade together`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("", 0, 0, 1000L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankKind.TOTAL_ZERO, h.state.kind)
        assertEquals(2, h.state.blankCount)
    }

    @Test
    fun `negative total pages rejects as invalid`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("卷一", 2, -1, 1000L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `whitespace only chapter counts blank`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("   ", 2, 5, 1000L))
        assertEquals(BlankKind.CHAPTER_UNTITLED, h.state.kind)
        assertEquals(1, h.state.blankCount)
    }

    @Test
    fun `multi blank lands in multi counter`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("", -1, 0, 1000L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(3, h.state.blankCount)
        assertEquals(1, h.stats.blankMultiCount)
    }

    @Test
    fun `fail event lands in failed stage`() {
        val h = host()
        h.dispatch(BlankEvent.Fail("blank-crash"))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals("blank-crash", h.reason)
    }

    @Test
    fun `reset returns to empty stage`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("卷一", 2, 5, 1000L))
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.NONE, h.state.kind)
    }

    @Test
    fun `stats snapshot keeps resolved count`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("卷一", 2, 5, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["resolvedCount"])
        assertEquals(0, snap["blankSingleCount"])
    }

    @Test
    fun `unknown page copy key is stable`() {
        val h = host()
        h.dispatch(BlankEvent.Probe("卷一", -1, 5, 1000L))
        assertEquals("blank.page.unknown", h.state.copyKey)
    }

    @Test
    fun `single blank mark hint and reason clears`() {
        val single = host()
        single.dispatch(BlankEvent.Probe("", 2, 5, 1000L))
        assertEquals(BlankMark.BLANK, single.lastMark)
        assertEquals("blank-single", single.lastHint)
        assertEquals("", single.reason)
        assertEquals(1, single.stats.blankSingleCount)

        val ready = host()
        ready.dispatch(BlankEvent.Probe("卷一", 2, 5, 1000L))
        assertEquals(BlankMark.PLAIN, ready.lastMark)
        assertEquals("", ready.lastHint)
    }

    @Test
    fun `fail marks failed and reset clears hint`() {
        val h = host()
        h.dispatch(BlankEvent.Fail("blank-crash"))
        assertEquals(BlankMark.FAILED, h.lastMark)
        assertEquals("blank-failed", h.lastHint)
        assertEquals("blank-crash", h.reason)

        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankMark.PLAIN, h.lastMark)
        assertEquals("", h.lastHint)
        assertEquals("", h.reason)
    }
}
