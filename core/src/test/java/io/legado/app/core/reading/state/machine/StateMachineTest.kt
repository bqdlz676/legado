package io.legado.app.core.reading.state.machine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadPhase] / [PhaseMachine] / [PhaseGuard] / [PhaseTrace] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：合法转移落新态并留痕；非法转移状态不动并留原因；
 * 前置守卫按选区有无 / 空否拒绝；环形留痕超容量丢最旧。
 */
class StateMachineTest {

    private val sel = GuardContext(hasSelection = true, selectionEmpty = false)
    private val emptySel = GuardContext(hasSelection = true, selectionEmpty = true)
    private val noSel = GuardContext.None

    @Test
    fun `Loading 到 Scrolling 合法放行`() {
        val m = PhaseMachine()
        val r = m.transition(ReadPhase.Scrolling, 100L, "open")
        assertTrue(r is TransitionResult.Accepted)
        assertEquals(ReadPhase.Scrolling, m.current())
    }

    @Test
    fun `放行留痕四段齐备`() {
        val m = PhaseMachine()
        val r = m.transition(ReadPhase.Scrolling, 123L, "open-book")
        val accepted = r as TransitionResult.Accepted
        assertEquals(ReadPhase.Loading, accepted.entry.from)
        assertEquals(ReadPhase.Scrolling, accepted.entry.to)
        assertEquals(123L, accepted.entry.nowMs)
        assertEquals("open-book", accepted.entry.source)
    }

    @Test
    fun `Loading 直跳 Selection 非法转移状态不动`() {
        val m = PhaseMachine()
        val r = m.transition(ReadPhase.Selection, 10L, "tap", sel)
        assertTrue(r is TransitionResult.Rejected)
        assertEquals(ReadPhase.Loading, m.current())
        assertEquals("illegal-transition:Loading->Selection", (r as TransitionResult.Rejected).reason)
    }

    @Test
    fun `非法转移不写留痕`() {
        val m = PhaseMachine()
        m.transition(ReadPhase.Translating, 1L, "x", sel)
        assertEquals(0, m.history().size)
    }

    @Test
    fun `Exiting 终态无向外转移`() {
        val m = PhaseMachine(ReadPhase.Exiting)
        val r = m.transition(ReadPhase.Scrolling, 1L, "back")
        assertTrue(r is TransitionResult.Rejected)
        assertEquals(ReadPhase.Exiting, m.current())
    }

    @Test
    fun `进 Selection 无选区被守卫拒绝`() {
        val m = PhaseMachine(ReadPhase.Scrolling)
        val r = m.transition(ReadPhase.Selection, 20L, "tap", noSel)
        assertTrue(r is TransitionResult.Rejected)
        assertEquals(PhaseGuard.REASON_NO_SELECTION, (r as TransitionResult.Rejected).reason)
        assertEquals(ReadPhase.Scrolling, m.current())
    }

    @Test
    fun `进 Translating 空选区被守卫拒绝`() {
        val m = PhaseMachine(ReadPhase.Selection)
        val r = m.transition(ReadPhase.Translating, 30L, "menu-translate", emptySel)
        assertTrue(r is TransitionResult.Rejected)
        assertEquals(PhaseGuard.REASON_SELECTION_EMPTY, (r as TransitionResult.Rejected).reason)
        assertEquals(ReadPhase.Selection, m.current())
    }

    @Test
    fun `进 Translating 无选区拒绝原因优先缺选区`() {
        val m = PhaseMachine(ReadPhase.Selection)
        val r = m.transition(ReadPhase.Translating, 30L, "menu-translate", noSel)
        assertEquals(PhaseGuard.REASON_NO_SELECTION, (r as TransitionResult.Rejected).reason)
    }

    @Test
    fun `非空选区进 Translating 放行`() {
        val m = PhaseMachine(ReadPhase.Selection)
        val r = m.transition(ReadPhase.Translating, 40L, "menu-translate", sel)
        assertTrue(r is TransitionResult.Accepted)
        assertEquals(ReadPhase.Translating, m.current())
    }

    @Test
    fun `放行后最近拒绝原因清空`() {
        val m = PhaseMachine(ReadPhase.Scrolling)
        m.transition(ReadPhase.Selection, 1L, "tap", noSel)
        assertTrue(m.lastRejection != null)
        m.transition(ReadPhase.Menu, 2L, "long-press")
        assertNull(m.lastRejection)
    }

    @Test
    fun `Menu 回 Selection 合法`() {
        val m = PhaseMachine(ReadPhase.Menu)
        val r = m.transition(ReadPhase.Selection, 50L, "menu-close", sel)
        assertTrue(r is TransitionResult.Accepted)
        assertEquals(ReadPhase.Selection, m.current())
    }

    @Test
    fun `环形留痕超容量丢最旧`() {
        val m = PhaseMachine(ReadPhase.Loading, traceCapacity = 3)
        m.transition(ReadPhase.Scrolling, 1L, "a")
        m.transition(ReadPhase.Selection, 2L, "b", sel)
        m.transition(ReadPhase.Menu, 3L, "c")
        m.transition(ReadPhase.Selection, 4L, "d", sel)
        val history = m.history()
        assertEquals(3, history.size)
        assertEquals(ReadPhase.Scrolling, history.first().from)
        assertEquals("b", history.first().source)
        assertEquals("d", history.last().source)
    }

    @Test
    fun `环形容量兜底为一`() {
        val t = PhaseTrace(0)
        assertEquals(1, t.capacity())
        t.record(ReadPhase.Loading, ReadPhase.Scrolling, 1L, "x")
        t.record(ReadPhase.Scrolling, ReadPhase.Menu, 2L, "y")
        assertEquals(1, t.size())
        assertEquals("y", t.last()!!.source)
    }

    @Test
    fun `空环 last 返 null`() {
        val t = PhaseTrace(4)
        assertNull(t.last())
        assertFalse(t.entries().isNotEmpty())
    }
}
