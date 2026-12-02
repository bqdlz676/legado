package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB05 主壳导航状态机单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：切槽压栈、连续返回到底、浮层开启拒切槽、浮层关闭还原焦点、深链跳转与返回、
 * 恢复态不压栈、未知槽位键名、空事件序列、返回栈深度上限淘汰。
 */
class NavShellReducerTest {

    private fun accepted(result: NavReduceResult): NavShellState {
        assertTrue("事件应被接受：$result", result is NavReduceResult.Accepted)
        return (result as NavReduceResult.Accepted).state
    }

    private fun rejected(result: NavReduceResult, reason: NavRejectReason): NavShellState {
        assertTrue("事件应被拒绝：$result", result is NavReduceResult.Rejected)
        val rejected = result as NavReduceResult.Rejected
        assertEquals(reason, rejected.reason)
        return rejected.state
    }

    // ─────────────────────────── 初始态 ───────────────────────────

    @Test
    fun `initial state opens on bookshelf with closed overlay and empty stack`() {
        val state = NavShellState.Initial
        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertEquals(TabSelectionSource.RESTORED, state.currentSource)
        assertTrue(state.backStack.isEmpty())
        assertEquals(OverlayStage.CLOSED, state.overlay)
        assertTrue(state.deepLink is NavDeepLink.None)
        assertFalse(state.isOverlayOpen)
    }

    // ─────────────────────────── 切槽压栈 ───────────────────────────

    @Test
    fun `click tab pushes previous tab onto back stack`() {
        val state = accepted(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.SelectTab(NavTab.EXPLORE, TabSelectionSource.CLICK),
            ),
        )
        assertEquals(NavTab.EXPLORE, state.currentTab)
        assertEquals(TabSelectionSource.CLICK, state.currentSource)
        assertEquals(listOf(NavTab.BOOKSHELF), state.backStack)
    }

    @Test
    fun `consecutive back pops one level at a time to original tab`() {
        var state = accepted(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.SelectTab(NavTab.EXPLORE, TabSelectionSource.CLICK),
            ),
        )
        state = accepted(
            NavShellReducer.reduce(
                state,
                NavShellEvent.SelectTab(NavTab.SETTINGS, TabSelectionSource.CLICK),
            ),
        )
        assertEquals(NavTab.SETTINGS, state.currentTab)
        assertEquals(listOf(NavTab.BOOKSHELF, NavTab.EXPLORE), state.backStack)

        state = accepted(NavShellReducer.reduce(state, NavShellEvent.GoBack))
        assertEquals(NavTab.EXPLORE, state.currentTab)
        assertEquals(listOf(NavTab.BOOKSHELF), state.backStack)

        state = accepted(NavShellReducer.reduce(state, NavShellEvent.GoBack))
        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertTrue(state.backStack.isEmpty())
        assertEquals(TabSelectionSource.CLICK, state.currentSource)
    }

    @Test
    fun `back at empty stack rejects with back stack empty`() {
        val state = rejected(
            NavShellReducer.reduce(NavShellState.Initial, NavShellEvent.GoBack),
            NavRejectReason.BACK_STACK_EMPTY,
        )
        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertTrue(state.backStack.isEmpty())
    }

    @Test
    fun `select current tab is idempotent and does not push`() {
        val state = accepted(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.SelectTab(NavTab.BOOKSHELF, TabSelectionSource.CLICK),
            ),
        )
        assertTrue(state.backStack.isEmpty())
        assertEquals(TabSelectionSource.RESTORED, state.currentSource)
    }

    // ─────────────────────────── 浮层闸口 ───────────────────────────

    @Test
    fun `overlay open rejects tab switch`() {
        var state = accepted(NavShellReducer.reduce(NavShellState.Initial, NavShellEvent.OpenOverlay))
        assertTrue(state.isOverlayOpen)

        state = rejected(
            NavShellReducer.reduce(
                state,
                NavShellEvent.SelectTab(NavTab.EXPLORE, TabSelectionSource.CLICK),
            ),
            NavRejectReason.OVERLAY_OPEN_BLOCKS_TAB_SWITCH,
        )
        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertTrue(state.backStack.isEmpty())
    }

    @Test
    fun `focus request while overlay closed rejects`() {
        val state = rejected(
            NavShellReducer.reduce(NavShellState.Initial, NavShellEvent.FocusOverlay),
            NavRejectReason.FOCUS_REQUEST_WHEN_CLOSED,
        )
        assertEquals(OverlayStage.CLOSED, state.overlay)
    }

    @Test
    fun `open then focus moves overlay to focused stage`() {
        var state = accepted(NavShellReducer.reduce(NavShellState.Initial, NavShellEvent.OpenOverlay))
        assertEquals(OverlayStage.OPENED, state.overlay)
        state = accepted(NavShellReducer.reduce(state, NavShellEvent.FocusOverlay))
        assertEquals(OverlayStage.FOCUSED, state.overlay)
    }

    @Test
    fun `close focused overlay marks focus returned to host`() {
        var state = accepted(NavShellReducer.reduce(NavShellState.Initial, NavShellEvent.OpenOverlay))
        state = accepted(NavShellReducer.reduce(state, NavShellEvent.FocusOverlay))
        state = accepted(NavShellReducer.reduce(state, NavShellEvent.CloseOverlay))
        assertEquals(OverlayStage.CLOSED, state.overlay)
        assertTrue(state.focusReturnedToHost)
        assertEquals(OverlayHeightTier.COLLAPSED, state.overlayHeight)
    }

    @Test
    fun `close opened overlay without focus does not mark focus returned`() {
        var state = accepted(NavShellReducer.reduce(NavShellState.Initial, NavShellEvent.OpenOverlay))
        state = accepted(NavShellReducer.reduce(state, NavShellEvent.CloseOverlay))
        assertEquals(OverlayStage.CLOSED, state.overlay)
        assertFalse(state.focusReturnedToHost)
    }

    @Test
    fun `close already closed overlay rejects`() {
        rejected(
            NavShellReducer.reduce(NavShellState.Initial, NavShellEvent.CloseOverlay),
            NavRejectReason.OVERLAY_ALREADY_CLOSED,
        )
    }

    @Test
    fun `overlay cannot open on non shelf tab`() {
        var state = accepted(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.SelectTab(NavTab.EXPLORE, TabSelectionSource.CLICK),
            ),
        )
        state = rejected(
            NavShellReducer.reduce(state, NavShellEvent.OpenOverlay),
            NavRejectReason.OVERLAY_ON_NON_SHELF_TAB,
        )
        assertEquals(OverlayStage.CLOSED, state.overlay)
    }

    @Test
    fun `back while overlay open rejects`() {
        val state = accepted(NavShellReducer.reduce(NavShellState.Initial, NavShellEvent.OpenOverlay))
        rejected(
            NavShellReducer.reduce(state, NavShellEvent.GoBack),
            NavRejectReason.OVERLAY_OPEN_BLOCKS_BACK,
        )
    }

    // ─────────────────────────── 深链跳转与返回 ───────────────────────────

    @Test
    fun `deep link jumps to target tab and records target`() {
        val state = accepted(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.OpenDeepLink("explore", "春秋左传", null),
            ),
        )
        assertEquals(NavTab.EXPLORE, state.currentTab)
        assertEquals(TabSelectionSource.DEEP_LINK, state.currentSource)
        assertEquals(listOf(NavTab.BOOKSHELF), state.backStack)
        assertTrue(state.deepLink is NavDeepLink.Target)
        val target = state.deepLink as NavDeepLink.Target
        assertEquals(NavTab.EXPLORE, target.tab)
        assertEquals("春秋左传", target.searchKey)
        assertEquals(null, target.searchScope)
    }

    @Test
    fun `back after deep link returns to original tab and clears target`() {
        var state = accepted(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.OpenDeepLink("my", "史记", "source::url"),
            ),
        )
        assertEquals(NavTab.SETTINGS, state.currentTab)
        state = accepted(NavShellReducer.reduce(state, NavShellEvent.GoBack))
        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertTrue(state.backStack.isEmpty())
        assertTrue(state.deepLink is NavDeepLink.None)
    }

    @Test
    fun `unknown deep link key rejects and records invalid reason`() {
        val state = rejected(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.OpenDeepLink("map", null, null),
            ),
            NavRejectReason.UNKNOWN_TAB,
        )
        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertTrue(state.deepLink is NavDeepLink.Invalid)
        val invalid = state.deepLink as NavDeepLink.Invalid
        assertFalse(invalid.reason.isBlank())
    }

    @Test
    fun `deep link to current tab records target without pushing`() {
        val state = accepted(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.OpenDeepLink("bookshelf", "论语", null),
            ),
        )
        assertEquals(NavTab.BOOKSHELF, state.currentTab)
        assertTrue(state.backStack.isEmpty())
        assertTrue(state.deepLink is NavDeepLink.Target)
    }

    // ─────────────────────────── 恢复态 ───────────────────────────

    @Test
    fun `restore snapshot does not push onto back stack`() {
        val prior = accepted(
            NavShellReducer.reduce(
                NavShellState.Initial,
                NavShellEvent.SelectTab(NavTab.EXPLORE, TabSelectionSource.CLICK),
            ),
        )
        val snapshot = prior.copy(
            currentTab = NavTab.SETTINGS,
            backStack = listOf(NavTab.EXPLORE, NavTab.BOOKSHELF),
        )
        val restored = accepted(
            NavShellReducer.reduce(prior, NavShellEvent.RestoreSnapshot(snapshot)),
        )
        assertEquals(NavTab.SETTINGS, restored.currentTab)
        assertEquals(listOf(NavTab.EXPLORE, NavTab.BOOKSHELF), restored.backStack)
    }

    @Test
    fun `restore forces restored source even if snapshot carries click source`() {
        val snapshot = NavShellState.Initial.copy(currentSource = TabSelectionSource.CLICK)
        val restored = accepted(
            NavShellReducer.reduce(NavShellState.Initial, NavShellEvent.RestoreSnapshot(snapshot)),
        )
        assertEquals(TabSelectionSource.RESTORED, restored.currentSource)
    }

    // ─────────────────────────── 序列与栈上限 ───────────────────────────

    @Test
    fun `empty event sequence leaves initial state unchanged`() {
        val state = NavShellReducer.reduceAll(NavShellState.Initial, emptyList())
        assertEquals(NavShellState.Initial, state)
    }

    @Test
    fun `back stack evicts oldest entry at depth cap`() {
        var state: NavShellState = NavShellState.Initial
        val switches = listOf(
            NavTab.EXPLORE,
            NavTab.SETTINGS,
            NavTab.EXPLORE,
            NavTab.SETTINGS,
            NavTab.EXPLORE,
            NavTab.SETTINGS,
        )
        for (tab in switches) {
            state = accepted(
                NavShellReducer.reduce(
                    state,
                    NavShellEvent.SelectTab(tab, TabSelectionSource.CLICK),
                ),
            )
        }
        assertEquals(NavShellState.MAX_BACK_STACK_DEPTH, state.backStack.size)
        // 最旧的 BOOKSHELF 已被淘汰，栈首为第二轮的 EXPLORE。
        assertEquals(NavTab.EXPLORE, state.backStack.first())
        assertEquals(NavTab.EXPLORE, state.backStack.last())
    }
}
