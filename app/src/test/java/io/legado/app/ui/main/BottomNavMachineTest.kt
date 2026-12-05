package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB110 底部导航每 Tab 返回栈状态机单测（纯 JVM，只用 org.junit，不触
 * Android / Compose 运行时）。
 *
 * 覆盖口径：首次切槽、来回切三趟保栈、重复点同槽回栈底与回退层数、返回键退一层、
 * 返回键跨槽回退、栈深超限拒绝、未知槽位拒绝、空栈回退拒绝、幂等、单槽序列、
 * 三槽交替历史、临界栈深、两槽深栈互不影响、栈深固定序、事件序回放稳定、
 * 空白页标识拒绝、拒绝不污染后续归约。
 */
class BottomNavMachineTest {

    private fun reduce(state: BottomNavState, event: BottomNavEvent): BottomNavResult =
        BottomNavMachine.reduce(state, event)

    private fun navigated(result: BottomNavResult): BottomNavState {
        assertTrue("应被接受并落地：$result", result is BottomNavResult.Navigated)
        return (result as BottomNavResult.Navigated).state
    }

    private fun rejected(
        result: BottomNavResult,
        reason: BottomNavRejectReason,
    ): BottomNavState {
        assertTrue("应被拒绝：$result", result is BottomNavResult.Rejected)
        val rejected = result as BottomNavResult.Rejected
        assertEquals(reason, rejected.reason)
        return rejected.stateBefore
    }

    private fun resetToRoot(result: BottomNavResult): BottomNavResult.ResetToRoot {
        assertTrue("应落回栈底：$result", result is BottomNavResult.ResetToRoot)
        return result as BottomNavResult.ResetToRoot
    }

    // ─────────────────────────── 初始态与首次切槽 ───────────────────────────

    @Test
    fun `initial state starts on bookshelf with root-only stacks`() {
        val state = BottomNavState.Initial

        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertTrue(state.history.isEmpty())
        NavTab.defaultOrder.forEach { tab ->
            assertEquals(1, state.depthOf(tab))
            assertEquals(listOf(BottomNavState.ROOT_PAGE_ID), state.stackOf(tab).pages)
        }
    }

    @Test
    fun `first switch to explore keeps bookshelf root stack`() {
        val state = navigated(
            reduce(BottomNavState.Initial, BottomNavEvent.SelectTab(NavTab.EXPLORE)),
        )

        assertEquals(NavTab.EXPLORE, state.currentTab)
        assertEquals(1, state.depthOf(NavTab.BOOKSHELF))
        assertEquals(1, state.depthOf(NavTab.EXPLORE))
        assertEquals(listOf(NavTab.BOOKSHELF), state.history)
    }

    // ─────────────────────────── 保栈与交替切换 ───────────────────────────

    @Test
    fun `switch back and forth three times keeps per-tab stacks`() {
        var state = BottomNavState.Initial
        state = navigated(reduce(state, BottomNavEvent.OpenPage("b-a")))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("e-1")))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("e-2")))
        repeat(3) {
            state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.BOOKSHELF)))
            state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))
        }

        assertEquals(listOf(BottomNavState.ROOT_PAGE_ID, "b-a"), state.stackOf(NavTab.BOOKSHELF).pages)
        assertEquals(listOf(BottomNavState.ROOT_PAGE_ID, "e-1", "e-2"), state.stackOf(NavTab.EXPLORE).pages)
    }

    @Test
    fun `three tabs alternate switches record history in fixed visit order`() {
        var state = BottomNavState.Initial
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.SETTINGS)))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))

        assertEquals(
            listOf(NavTab.BOOKSHELF, NavTab.EXPLORE, NavTab.SETTINGS),
            state.history,
        )
    }

    @Test
    fun `deep stacks of two tabs do not affect each other`() {
        var state = BottomNavState.Initial
        state = navigated(reduce(state, BottomNavEvent.OpenPage("b1")))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("b2")))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("b3")))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("e1")))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.BOOKSHELF)))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("e2")))

        assertEquals(4, state.depthOf(NavTab.BOOKSHELF))
        assertEquals(3, state.depthOf(NavTab.EXPLORE))
        assertEquals(listOf(BottomNavState.ROOT_PAGE_ID, "b1", "b2", "b3"), state.stackOf(NavTab.BOOKSHELF).pages)
        assertEquals(listOf(BottomNavState.ROOT_PAGE_ID, "e1", "e2"), state.stackOf(NavTab.EXPLORE).pages)
    }

    // ─────────────────────────── 重复点回栈底 ───────────────────────────

    @Test
    fun `repeat tap current tab resets to root and reports popped count`() {
        var state = BottomNavState.Initial
        state = navigated(reduce(state, BottomNavEvent.OpenPage("a")))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("b")))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("c")))

        val reset = resetToRoot(reduce(state, BottomNavEvent.SelectTab(NavTab.BOOKSHELF)))

        assertEquals(NavTab.BOOKSHELF, reset.tab)
        assertEquals(3, reset.popped)
        assertEquals(1, reset.state.depthOf(NavTab.BOOKSHELF))
        assertEquals(listOf(BottomNavState.ROOT_PAGE_ID), reset.state.stackOf(NavTab.BOOKSHELF).pages)
    }

    @Test
    fun `repeat tap on root tab reports zero and stays idempotent`() {
        val reset = resetToRoot(reduce(BottomNavState.Initial, BottomNavEvent.SelectTab(NavTab.BOOKSHELF)))

        assertEquals(0, reset.popped)
        assertEquals(BottomNavState.Initial, reset.state)
    }

    @Test
    fun `reset to root only clears tapped tab`() {
        var state = BottomNavState.Initial
        state = navigated(reduce(state, BottomNavEvent.OpenPage("b1")))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("e1")))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.BOOKSHELF)))

        val reset = resetToRoot(reduce(state, BottomNavEvent.SelectTab(NavTab.BOOKSHELF)))

        assertEquals(1, reset.state.depthOf(NavTab.BOOKSHELF))
        assertEquals(2, reset.state.depthOf(NavTab.EXPLORE))
    }

    // ─────────────────────────── 返回键 ───────────────────────────

    @Test
    fun `go back pops one page from current tab`() {
        var state = BottomNavState.Initial
        state = navigated(reduce(state, BottomNavEvent.OpenPage("a")))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("b")))

        state = navigated(reduce(state, BottomNavEvent.GoBack))

        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertEquals(2, state.depthOf(NavTab.BOOKSHELF))
        assertEquals(listOf(BottomNavState.ROOT_PAGE_ID, "a"), state.stackOf(NavTab.BOOKSHELF).pages)
    }

    @Test
    fun `go back crosses to adjacent history tab`() {
        var state = BottomNavState.Initial
        state = navigated(reduce(state, BottomNavEvent.OpenPage("a")))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))

        state = navigated(reduce(state, BottomNavEvent.GoBack))

        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertEquals(listOf(BottomNavState.ROOT_PAGE_ID, "a"), state.stackOf(NavTab.BOOKSHELF).pages)
        assertTrue(state.history.isEmpty())
    }

    @Test
    fun `back first drains current tab stack then crosses to history`() {
        var state = BottomNavState.Initial
        state = navigated(reduce(state, BottomNavEvent.OpenPage("a")))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("e1")))

        state = navigated(reduce(state, BottomNavEvent.GoBack))
        assertEquals(NavTab.EXPLORE, state.currentTab)
        assertEquals(1, state.depthOf(NavTab.EXPLORE))

        state = navigated(reduce(state, BottomNavEvent.GoBack))
        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertEquals(listOf(BottomNavState.ROOT_PAGE_ID, "a"), state.stackOf(NavTab.BOOKSHELF).pages)
    }

    @Test
    fun `back with empty history and root stack rejected`() {
        val before = rejected(
            reduce(BottomNavState.Initial, BottomNavEvent.GoBack),
            BottomNavRejectReason.BACK_STACK_EMPTY,
        )
        assertEquals(BottomNavState.Initial, before)
    }

    // ─────────────────────────── 边界拒绝 ───────────────────────────

    @Test
    fun `open page beyond depth limit rejected`() {
        var state = BottomNavState.Initial
        repeat(BottomNavState.MAX_STACK_DEPTH - 1) {
            state = navigated(reduce(state, BottomNavEvent.OpenPage("p$it")))
        }
        assertEquals(BottomNavState.MAX_STACK_DEPTH, state.depthOf(NavTab.BOOKSHELF))

        val before = rejected(
            reduce(state, BottomNavEvent.OpenPage("overflow")),
            BottomNavRejectReason.STACK_OVER_LIMIT,
        )
        assertEquals(BottomNavState.MAX_STACK_DEPTH, before.depthOf(NavTab.BOOKSHELF))
    }

    @Test
    fun `depth exactly at limit accepted then next push rejected`() {
        var state = BottomNavState.Initial
        repeat(BottomNavState.MAX_STACK_DEPTH - 1) { index ->
            state = navigated(reduce(state, BottomNavEvent.OpenPage("p$index")))
        }
        assertEquals(BottomNavState.MAX_STACK_DEPTH, state.depthOf(NavTab.BOOKSHELF))

        val over = reduce(state, BottomNavEvent.OpenPage("one-too-many"))
        assertTrue(over is BottomNavResult.Rejected)
        assertEquals(BottomNavRejectReason.STACK_OVER_LIMIT, (over as BottomNavResult.Rejected).reason)
    }

    @Test
    fun `unknown tab key rejected`() {
        val before = rejected(
            reduce(BottomNavState.Initial, BottomNavEvent.SelectTabByKey("rss")),
            BottomNavRejectReason.UNKNOWN_TAB,
        )
        assertEquals(BottomNavState.Initial, before)
    }

    @Test
    fun `blank page id rejected`() {
        val before = rejected(
            reduce(BottomNavState.Initial, BottomNavEvent.OpenPage("   ")),
            BottomNavRejectReason.BLANK_PAGE_ID,
        )
        assertEquals(1, before.depthOf(NavTab.BOOKSHELF))
    }

    // ─────────────────────────── 幂等与确定性 ───────────────────────────

    @Test
    fun `same rejected input twice yields equal state`() {
        val first = reduce(BottomNavState.Initial, BottomNavEvent.GoBack)
        val second = reduce(BottomNavState.Initial, BottomNavEvent.GoBack)

        assertEquals(first, second)
        assertTrue(first is BottomNavResult.Rejected)
    }

    @Test
    fun `single tab push and back sequence stays on bookshelf`() {
        var state = BottomNavState.Initial
        state = navigated(reduce(state, BottomNavEvent.OpenPage("a")))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("b")))
        state = navigated(reduce(state, BottomNavEvent.GoBack))
        state = navigated(reduce(state, BottomNavEvent.OpenPage("c")))

        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertEquals(listOf(BottomNavState.ROOT_PAGE_ID, "a", "c"), state.stackOf(NavTab.BOOKSHELF).pages)
    }

    @Test
    fun `depths follow fixed tab order independent of visitation order`() {
        var state = BottomNavState.Initial
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.SETTINGS)))
        state = navigated(reduce(state, BottomNavEvent.SelectTab(NavTab.EXPLORE)))

        val depths = state.depths()
        assertEquals(NavTab.defaultOrder, depths.map { it.tab })
    }

    @Test
    fun `event sequence replay produces identical final state`() {
        val events = listOf(
            BottomNavEvent.OpenPage("a"),
            BottomNavEvent.SelectTab(NavTab.EXPLORE),
            BottomNavEvent.OpenPage("e1"),
            BottomNavEvent.SelectTab(NavTab.SETTINGS),
            BottomNavEvent.GoBack,
            BottomNavEvent.SelectTabByKey("bookshelf"),
        )

        val first = BottomNavMachine.reduceAll(BottomNavState.Initial, events)
        val second = BottomNavMachine.reduceAll(BottomNavState.Initial, events)

        assertEquals(first, second)
        assertEquals(NavTab.BOOKSHELF, first.currentTab)
    }

    @Test
    fun `rejected event does not poison later accepted event`() {
        val events = listOf(
            BottomNavEvent.SelectTabByKey("nope"),
            BottomNavEvent.OpenPage("  "),
            BottomNavEvent.SelectTab(NavTab.EXPLORE),
        )
        val state = BottomNavMachine.reduceAll(BottomNavState.Initial, events)

        assertEquals(NavTab.EXPLORE, state.currentTab)
        assertEquals(1, state.depthOf(NavTab.EXPLORE))
    }

    @Test
    fun `empty event sequence returns initial`() {
        val state = BottomNavMachine.reduceAll(BottomNavState.Initial, emptyList())
        assertEquals(BottomNavState.Initial, state)
    }
}
