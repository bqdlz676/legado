package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB46 底部 Tab 切换方向与动效档位状态机单测（纯 JVM，只用 org.junit，不触
 * Android / Compose 运行时）。
 *
 * 覆盖口径：左向 / 右向切换、同槽位忽略、去抖抑制、去抖窗口临界相等放行、超窗口正常
 * 切换、三档时长映射、非法档位拒绝、非法槽位拒绝、落地回静止、幂等、连点三次、
 * 切回原槽位、在途动画窗口内 / 窗口外新请求、抑制目标留痕且窗口后可正常切换、
 * 空事件序列、拒绝不污染后续归约、档名键大小写不敏感解析。
 */
class TabTransitionMachineTest {

    private fun switching(state: TabTransitionState): TabTransitionState.Switching {
        assertTrue("应处于切换中：$state", state is TabTransitionState.Switching)
        return state as TabTransitionState.Switching
    }

    private fun rejected(
        state: TabTransitionState,
        reason: TransitionRejectReason,
    ): TabTransitionState {
        assertTrue("应被拒绝：$state", state is TabTransitionState.Rejected)
        val rejected = state as TabTransitionState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected.stateBefore
    }

    private fun select(
        state: TabTransitionState,
        tab: NavTab,
        tier: TransitionTier = TransitionTier.MEDIUM,
        now: Long = 1000L,
    ): TabTransitionState = TabTransitionMachine.reduce(
        state,
        TabTransitionEvent.SelectTab(tab, tier, now),
    )

    // ─────────────────────────── 初始态与方向判定 ───────────────────────────

    @Test
    fun `initial state is idle on bookshelf`() {
        val state = TabTransitionState.Initial
        assertTrue(state is TabTransitionState.Idle)
        assertEquals(NavTab.BOOKSHELF, (state as TabTransitionState.Idle).current)
    }

    @Test
    fun `bookshelf to settings transitions left`() {
        val state = switching(select(TabTransitionState.Initial, NavTab.SETTINGS, now = 1000L))

        assertEquals(NavTab.BOOKSHELF, state.from)
        assertEquals(NavTab.SETTINGS, state.target)
        assertEquals(TransitionDirection.LEFT, state.direction)
        assertEquals(TransitionTier.MEDIUM, state.tier)
        assertEquals(1000L, state.startedAtMillis)
    }

    @Test
    fun `settings to bookshelf transitions right`() {
        val started = TabTransitionState.Idle(NavTab.SETTINGS)
        val state = switching(select(started, NavTab.BOOKSHELF, now = 1000L))

        assertEquals(NavTab.SETTINGS, state.from)
        assertEquals(NavTab.BOOKSHELF, state.target)
        assertEquals(TransitionDirection.RIGHT, state.direction)
    }

    @Test
    fun `bookshelf to explore transitions left one step`() {
        val state = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))

        assertEquals(TransitionDirection.LEFT, state.direction)
        assertEquals(NavTab.EXPLORE, state.target)
    }

    @Test
    fun `explore to bookshelf transitions right one step`() {
        val started = TabTransitionState.Idle(NavTab.EXPLORE)
        val state = switching(select(started, NavTab.BOOKSHELF, now = 1000L))

        assertEquals(TransitionDirection.RIGHT, state.direction)
    }

    // ─────────────────────────── 同槽位忽略 ───────────────────────────

    @Test
    fun `same tab request is ignored without animation`() {
        val state = select(TabTransitionState.Initial, NavTab.BOOKSHELF, now = 1000L)

        assertTrue(state is TabTransitionState.SameTabIgnored)
        val ignored = state as TabTransitionState.SameTabIgnored
        assertEquals(NavTab.BOOKSHELF, ignored.attempted)
        assertEquals(1000L, ignored.atMillis)
    }

    @Test
    fun `same tab request repeated yields equal ignored state`() {
        val first = select(TabTransitionState.Initial, NavTab.BOOKSHELF, now = 1000L)
        val second = select(first, NavTab.BOOKSHELF, now = 1000L)

        assertEquals(first, second)
        assertTrue(second is TabTransitionState.SameTabIgnored)
    }

    // ─────────────────────────── 去抖窗口 ───────────────────────────

    @Test
    fun `second click within debounce window is suppressed`() {
        val first = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))
        val second = select(first, NavTab.SETTINGS, now = 1100L)

        assertTrue(second is TabTransitionState.DebounceSuppressed)
        val suppressed = second as TabTransitionState.DebounceSuppressed
        assertEquals(NavTab.BOOKSHELF, suppressed.current)
        assertEquals(NavTab.SETTINGS, suppressed.suppressedTarget)
        assertEquals(1100L, suppressed.suppressedAtMillis)
        assertEquals(1000L, suppressed.lastAcceptedAtMillis)
    }

    @Test
    fun `click exactly at debounce boundary is accepted`() {
        val first = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))
        val second = switching(select(first, NavTab.SETTINGS, now = 1250L))

        assertEquals(NavTab.SETTINGS, second.target)
        assertEquals(TransitionDirection.LEFT, second.direction)
    }

    @Test
    fun `click beyond debounce window switches normally`() {
        val first = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))
        val second = switching(select(first, NavTab.SETTINGS, now = 1251L))

        assertEquals(NavTab.SETTINGS, second.target)
    }

    @Test
    fun `three rapid clicks only first starts switching`() {
        val first = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))
        val second = select(first, NavTab.SETTINGS, now = 1100L)
        val third = select(second, NavTab.SETTINGS, now = 1200L)

        assertTrue(second is TabTransitionState.DebounceSuppressed)
        assertTrue(third is TabTransitionState.DebounceSuppressed)
        assertEquals(NavTab.SETTINGS, (third as TabTransitionState.DebounceSuppressed).suppressedTarget)
    }

    @Test
    fun `new request while switching within window is suppressed`() {
        val inFlight = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))
        val late = select(inFlight, NavTab.SETTINGS, now = 1150L)

        assertTrue(late is TabTransitionState.DebounceSuppressed)
        assertEquals(NavTab.BOOKSHELF, (late as TabTransitionState.DebounceSuppressed).current)
    }

    @Test
    fun `new request while switching beyond window starts new switching`() {
        val inFlight = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))
        val late = switching(select(inFlight, NavTab.SETTINGS, now = 1300L))

        assertEquals(NavTab.BOOKSHELF, late.from)
        assertEquals(NavTab.SETTINGS, late.target)
    }

    @Test
    fun `suppressed target retained and later click after window switches`() {
        val first = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))
        val suppressed = select(first, NavTab.SETTINGS, now = 1100L)
        val later = switching(select(suppressed, NavTab.SETTINGS, now = 1400L))

        assertEquals(NavTab.BOOKSHELF, later.from)
        assertEquals(NavTab.SETTINGS, later.target)
    }

    // ─────────────────────────── 时长档映射 ───────────────────────────

    @Test
    fun `short tier maps to 120ms`() {
        assertEquals(120L, TransitionTier.SHORT.durationMillis)
    }

    @Test
    fun `medium tier maps to 200ms`() {
        assertEquals(200L, TransitionTier.MEDIUM.durationMillis)
    }

    @Test
    fun `long tier maps to 280ms`() {
        assertEquals(280L, TransitionTier.LONG.durationMillis)
    }

    @Test
    fun `tier keys resolve case-insensitively`() {
        assertEquals(TransitionTier.SHORT, TransitionTier.byKey("short"))
        assertEquals(TransitionTier.MEDIUM, TransitionTier.byKey("MEDIUM"))
        assertEquals(TransitionTier.LONG, TransitionTier.byKey("L"))
    }

    // ─────────────────────────── 拒绝分支 ───────────────────────────

    @Test
    fun `unknown tier key rejected illegal tier`() {
        val state = TabTransitionMachine.reduce(
            TabTransitionState.Initial,
            TabTransitionEvent.SelectByKey("explore", "fast", 1000L),
        )
        val before = rejected(state, TransitionRejectReason.ILLEGAL_TIER)
        assertEquals(TabTransitionState.Initial, before)
    }

    @Test
    fun `unknown tab key rejected illegal tab`() {
        val state = TabTransitionMachine.reduce(
            TabTransitionState.Initial,
            TabTransitionEvent.SelectByKey("rss", "medium", 1000L),
        )
        val before = rejected(state, TransitionRejectReason.ILLEGAL_TAB)
        assertEquals(TabTransitionState.Initial, before)
    }

    @Test
    fun `blank tab key rejected illegal tab`() {
        val state = TabTransitionMachine.reduce(
            TabTransitionState.Initial,
            TabTransitionEvent.SelectByKey("  ", "medium", 1000L),
        )
        rejected(state, TransitionRejectReason.ILLEGAL_TAB)
    }

    // ─────────────────────────── 落地与幂等 ───────────────────────────

    @Test
    fun `switch finished returns idle at target`() {
        val inFlight = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))
        val settled = TabTransitionMachine.reduce(inFlight, TabTransitionEvent.SwitchFinished)

        assertTrue(settled is TabTransitionState.Idle)
        assertEquals(NavTab.EXPLORE, (settled as TabTransitionState.Idle).current)
    }

    @Test
    fun `repeated finished on idle is idempotent`() {
        val inFlight = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))
        val settled = TabTransitionMachine.reduce(inFlight, TabTransitionEvent.SwitchFinished)
        val again = TabTransitionMachine.reduce(settled, TabTransitionEvent.SwitchFinished)

        assertEquals(settled, again)
    }

    @Test
    fun `switch back to original tab after finish`() {
        val out = switching(select(TabTransitionState.Initial, NavTab.EXPLORE, now = 1000L))
        val settled = TabTransitionMachine.reduce(out, TabTransitionEvent.SwitchFinished)
        val back = switching(select(settled, NavTab.BOOKSHELF, now = 2000L))

        assertEquals(NavTab.EXPLORE, back.from)
        assertEquals(NavTab.BOOKSHELF, back.target)
        assertEquals(TransitionDirection.RIGHT, back.direction)
    }

    // ─────────────────────────── 序列归约 ───────────────────────────

    @Test
    fun `empty event sequence returns initial`() {
        val state = TabTransitionMachine.reduceAll(TabTransitionState.Initial, emptyList())
        assertEquals(TabTransitionState.Initial, state)
    }

    @Test
    fun `rejected event does not poison later accepted request`() {
        val events = listOf(
            TabTransitionEvent.SelectByKey("nope", "medium", 1000L),
            TabTransitionEvent.SelectTab(NavTab.EXPLORE, TransitionTier.SHORT, 1001L),
        )
        val state = TabTransitionMachine.reduceAll(TabTransitionState.Initial, events)

        assertTrue(state is TabTransitionState.Switching)
        assertEquals(NavTab.EXPLORE, (state as TabTransitionState.Switching).target)
        assertFalse(state is TabTransitionState.Rejected)
    }
}
