package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB221 · Tab 切换方向与动效档位状态机回归 pin 契约测试（决策表钉既有行为；纯 JVM，
 * 只用 org.junit，不引 Android / Compose 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义（W22），只把 [TabTransitionMachine] /
 * [TabTransitionState] 既有公开入口尚未被 [TabTransitionMachineTest] 按行号钉死的
 * 分支逐条补钉：每条断言注释标注被 pin 的源码文件与行号；阈值沿用既有实现，不新增口径。
 *
 * 〔与既有测试分工〕左右向切换、同槽忽略、去抖窗口临界 / 超窗、三档时长映射、两类拒绝、
 * 落地回静止、空序列等主路径已由 [TabTransitionMachineTest] 覆盖；本件只补：键名解析
 * 成功路径、档位键 null 分支、时钟回拨负间隔抑制、静止态落地幂等同实例、拒绝态快照留痕
 * 与基准槽回退、序列归约含落地收口、槽位别名键解析。
 */
class MainPin2TabTransitionContractTest {

    private fun switching(state: TabTransitionState): TabTransitionState.Switching {
        assertTrue("应处于切换中：$state", state is TabTransitionState.Switching)
        return state as TabTransitionState.Switching
    }

    // ---- 键名解析成功路径 ----

    /** 槽位别名键 + 档位短别名键解析成功后进入切换中，目标槽 / 档位 / 方向一并落快照。 */
    @Test
    fun pin_selectByKeyResolvesAliasKeysToSwitching() {
        // TabTransitionMachine.kt:55-59 槽位先解析、再解析档位，成功后转 SelectTab 进入切换中
        // TabTransitionState.kt:63 "S" → SHORT；NavShellState.kt:44 "explore" → EXPLORE
        val state = TabTransitionMachine.reduce(
            TabTransitionState.Initial,
            TabTransitionEvent.SelectByKey("explore", "S", 1000L),
        )
        val switching = switching(state)
        assertEquals(NavTab.EXPLORE, switching.target)
        assertEquals(TransitionTier.SHORT, switching.tier)
        assertEquals(TransitionDirection.LEFT, switching.direction)
    }

    // ---- 档位键 null 分支 ----

    /** 未知 / 纯空白 / null 档位键返回 null；合法单字母别名仍解析到对应档位，不静默兜底。 */
    @Test
    fun pin_tierByKeyNullForBlankUnknownAndNull() {
        // TabTransitionState.kt:62-67 大小写不敏感解析；未知 / 空白 / null 键返回 null，
        // 由归约器走显式拒绝分支，不做静默兜底档位
        assertNull(TransitionTier.byKey(null))
        assertNull(TransitionTier.byKey("  "))
        assertNull(TransitionTier.byKey("fast"))
        assertEquals(TransitionTier.MEDIUM, TransitionTier.byKey("M"))
    }

    // ---- 时钟回拨负间隔抑制 ----

    /** 时钟回拨导致间隔为负时，仍按「严格小于去抖窗口」判抑制，目标槽留痕不吞结果。 */
    @Test
    fun pin_negativeElapsedClockRollbackIsSuppressed() {
        // TabTransitionMachine.kt:76-77 elapsed < DEBOUNCE_WINDOW_MILLIS 即抑制；
        // 注释含时钟回拨导致的负间隔，同窗口内一并抑制
        val first = switching(
            TabTransitionMachine.reduce(
                TabTransitionState.Initial,
                TabTransitionEvent.SelectTab(NavTab.EXPLORE, TransitionTier.MEDIUM, 1000L),
            ),
        )
        val rolledBack = TabTransitionMachine.reduce(
            first,
            TabTransitionEvent.SelectTab(NavTab.SETTINGS, TransitionTier.MEDIUM, 900L),
        )
        assertTrue(rolledBack is TabTransitionState.DebounceSuppressed)
        val suppressed = rolledBack as TabTransitionState.DebounceSuppressed
        assertEquals(NavTab.BOOKSHELF, suppressed.current)
        assertEquals(NavTab.SETTINGS, suppressed.suppressedTarget)
        assertEquals(1000L, suppressed.lastAcceptedAtMillis)
    }

    // ---- 非切换中态落地幂等 ----

    /** 静止态下发落地确认属 else 幂等放行，快照原样返回同一实例，不凭空造切换中态。 */
    @Test
    fun pin_switchFinishedOnIdleIsIdempotentSameInstance() {
        // TabTransitionMachine.kt:97-100 finish：仅 Switching → Idle(target)，其余态 else 原样放行
        val next = TabTransitionMachine.reduce(
            TabTransitionState.Initial,
            TabTransitionEvent.SwitchFinished,
        )
        assertSame(TabTransitionState.Initial, next)
        assertTrue(next is TabTransitionState.Idle)
    }

    // ---- 拒绝态快照留痕与基准槽回退 ----

    /** 拒绝前快照原样保留；拒绝态取可见槽位时回退到 stateBefore 再取，基准槽不丢失。 */
    @Test
    fun pin_rejectedKeepsStateBeforeAndFallsBackHolder() {
        // TabTransitionState.kt:151-154 Rejected(reason, stateBefore) 原样保留拒绝前快照
        // TabTransitionMachine.kt:111 拒绝态 currentTab 回退到 stateBefore 再取可见槽位
        val prior = switching(
            TabTransitionMachine.reduce(
                TabTransitionState.Initial,
                TabTransitionEvent.SelectTab(NavTab.EXPLORE, TransitionTier.MEDIUM, 1000L),
            ),
        )
        val rejected = TabTransitionMachine.reduce(
            prior,
            TabTransitionEvent.SelectByKey("explore", "nope", 1000L),
        )
        assertTrue(rejected is TabTransitionState.Rejected)
        val rej = rejected as TabTransitionState.Rejected
        assertEquals(TransitionRejectReason.ILLEGAL_TIER, rej.reason)
        assertEquals(prior, rej.stateBefore)

        // 回退基准槽 = 拒绝前 Switching 的 from；再点同槽仍落 SameTabIgnored
        val same = TabTransitionMachine.reduce(
            rejected,
            TabTransitionEvent.SelectTab(NavTab.BOOKSHELF, TransitionTier.MEDIUM, 1100L),
        )
        assertTrue(same is TabTransitionState.SameTabIgnored)
        assertEquals(NavTab.BOOKSHELF, (same as TabTransitionState.SameTabIgnored).attempted)
    }

    // ---- 序列归约含落地收口 ----

    /** 一串「选中 → 落地确认」事件归约后收口回静止在目标槽，序列末态确定。 */
    @Test
    fun pin_reduceAllSelectThenFinishEndsIdleAtTarget() {
        // TabTransitionMachine.kt:39-48 reduceAll 顺序归约；:97-98 Switching 落地收口回 Idle(target)
        val events = listOf(
            TabTransitionEvent.SelectTab(NavTab.EXPLORE, TransitionTier.MEDIUM, 1000L),
            TabTransitionEvent.SwitchFinished,
        )
        val state = TabTransitionMachine.reduceAll(TabTransitionState.Initial, events)
        assertTrue(state is TabTransitionState.Idle)
        assertEquals(NavTab.EXPLORE, (state as TabTransitionState.Idle).current)
    }

    // ---- 槽位别名键解析 ----

    /** 槽位别名键解析到在册三槽；空白 / null 键返回 null，由归约器走显式拒绝。 */
    @Test
    fun pin_navTabAliasKeysResolveToRegisteredTabs() {
        // NavShellState.kt:43-45 别名键：shelf→书架、discovery→发现、my→设置；:46 未知 / 空白返回 null
        assertEquals(NavTab.BOOKSHELF, NavTab.byKey("shelf"))
        assertEquals(NavTab.EXPLORE, NavTab.byKey("discovery"))
        assertEquals(NavTab.SETTINGS, NavTab.byKey("my"))
        assertNull(NavTab.byKey(""))
        assertNull(NavTab.byKey(null))
    }
}
