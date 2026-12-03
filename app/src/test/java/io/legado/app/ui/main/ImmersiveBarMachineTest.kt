package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB159 顶部栏 / 状态栏显隐三档状态机单测（纯 JVM，只用 org.junit，不触
 * Android / Compose 运行时）。
 *
 * 覆盖口径：默认档、切常显 / 自动隐藏 / 常隐、切档回报前档、恢复到前档、阈值 0 拒绝、
 * 阈值负拒绝、位移非正拒绝、缺阈值拒绝、档未知拒绝、常显常隐冲突拒绝、同档重复切幂等、
 * 延迟锚点常量、三档轮转、恢复后再切、沉浸互切不覆盖记忆、并置单真 / 皆假、无前档恢复
 * 拒绝、拒绝不污染后续、空序列、大样本抽样回放、确定序。
 */
class ImmersiveBarMachineTest {

    private fun reduce(state: ImmersiveBarState, event: ImmersiveBarEvent): ImmersiveBarResult =
        ImmersiveBarMachine.reduce(state, event)

    private fun switched(result: ImmersiveBarResult): ImmersiveBarState {
        assertTrue("应被接受并落地：$result", result is ImmersiveBarResult.Switched)
        return (result as ImmersiveBarResult.Switched).state
    }

    private fun switchedWithPrevious(result: ImmersiveBarResult): ImmersiveBarResult.Switched {
        assertTrue("应落已切换：$result", result is ImmersiveBarResult.Switched)
        return result as ImmersiveBarResult.Switched
    }

    private fun restored(result: ImmersiveBarResult): ImmersiveBarResult.Restored {
        assertTrue("应落已恢复：$result", result is ImmersiveBarResult.Restored)
        return result as ImmersiveBarResult.Restored
    }

    private fun rejected(
        result: ImmersiveBarResult,
        reason: ImmersiveBarRejectReason,
    ): ImmersiveBarState {
        assertTrue("应被拒绝：$result", result is ImmersiveBarResult.Rejected)
        val rejected = result as ImmersiveBarResult.Rejected
        assertEquals(reason, rejected.reason)
        return rejected.stateBefore
    }

    // ─────────────────────────── 默认档与首次切档 ───────────────────────────

    @Test
    fun `initial state defaults to always visible with no memory`() {
        val state = ImmersiveBarState.Initial

        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, state.current)
        assertNull(state.remembered)
        assertNull(state.autoHideDelayMillis)
        assertNull(state.scrollTriggerOffsetPx)
    }

    @Test
    fun `switch to auto hide stores thresholds and keeps visible previous`() {
        val result = reduce(
            ImmersiveBarState.Initial,
            ImmersiveBarEvent.SelectMode(
                ImmersiveBarMode.AUTO_HIDE,
                ImmersiveBarState.DEFAULT_AUTO_HIDE_DELAY_MILLIS,
                ImmersiveBarState.DEFAULT_SCROLL_TRIGGER_OFFSET_PX,
            ),
        )
        val state = switched(result)
        val switched = switchedWithPrevious(result)

        assertEquals(ImmersiveBarMode.AUTO_HIDE, state.current)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, switched.previous)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, state.remembered)
        assertEquals(ImmersiveBarState.DEFAULT_AUTO_HIDE_DELAY_MILLIS, state.autoHideDelayMillis)
        assertEquals(ImmersiveBarState.DEFAULT_SCROLL_TRIGGER_OFFSET_PX, state.scrollTriggerOffsetPx)
    }

    @Test
    fun `switch to always hidden reports visible as previous`() {
        val result = reduce(
            ImmersiveBarState.Initial,
            ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_HIDDEN, null, null),
        )

        val switched = switchedWithPrevious(result)
        assertEquals(ImmersiveBarMode.ALWAYS_HIDDEN, switched.current)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, switched.previous)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, switched.state.remembered)
    }

    @Test
    fun `switch back to always visible clears immersive memory`() {
        var state = switched(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_HIDDEN, null, null),
            ),
        )
        state = switched(reduce(state, ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_VISIBLE, null, null)))

        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, state.current)
        assertNull(state.remembered)
    }

    // ─────────────────────────── 前档记忆与恢复 ───────────────────────────

    @Test
    fun `switch reports previous mode on each change`() {
        var state = switched(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 2000L, 16),
            ),
        )
        val second = reduce(
            state,
            ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_HIDDEN, null, null),
        )

        val switched = switchedWithPrevious(second)
        assertEquals(ImmersiveBarMode.ALWAYS_HIDDEN, switched.current)
        assertEquals(ImmersiveBarMode.AUTO_HIDE, switched.previous)
    }

    @Test
    fun `restore previous returns remembered visible after entering immersive`() {
        var state = switched(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 2000L, 16),
            ),
        )

        val restored = restored(reduce(state, ImmersiveBarEvent.RestorePrevious))

        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, restored.restoredTo)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, restored.state.current)
        assertNull(restored.state.remembered)
        assertNull(restored.state.autoHideDelayMillis)
        assertNull(restored.state.scrollTriggerOffsetPx)
    }

    @Test
    fun `restore with no previous rejected`() {
        val before = rejected(
            reduce(ImmersiveBarState.Initial, ImmersiveBarEvent.RestorePrevious),
            ImmersiveBarRejectReason.RESTORE_NO_PREVIOUS,
        )
        assertEquals(ImmersiveBarState.Initial, before)
    }

    @Test
    fun `switch between immersive modes keeps remembered visible`() {
        var state = switched(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 2000L, 16),
            ),
        )
        state = switched(
            reduce(state, ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_HIDDEN, null, null)),
        )

        assertEquals(ImmersiveBarMode.ALWAYS_HIDDEN, state.current)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, state.remembered)

        val restored = restored(reduce(state, ImmersiveBarEvent.RestorePrevious))
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, restored.restoredTo)
    }

    @Test
    fun `after restore switching again enters immersive and remembers visible`() {
        var state = switched(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_HIDDEN, null, null),
            ),
        )
        state = restored(reduce(state, ImmersiveBarEvent.RestorePrevious)).state
        state = switched(
            reduce(
                state,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 1500L, 12),
            ),
        )

        assertEquals(ImmersiveBarMode.AUTO_HIDE, state.current)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, state.remembered)
        assertEquals(1500L, state.autoHideDelayMillis)
        assertEquals(12, state.scrollTriggerOffsetPx)
    }

    // ─────────────────────────── 自动隐藏阈值边界 ───────────────────────────

    @Test
    fun `auto hide with missing delay rejected`() {
        val before = rejected(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, null, 16),
            ),
            ImmersiveBarRejectReason.AUTO_HIDE_MISSING_THRESHOLD,
        )
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, before.current)
    }

    @Test
    fun `auto hide with missing offset rejected`() {
        val before = rejected(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 2000L, null),
            ),
            ImmersiveBarRejectReason.AUTO_HIDE_MISSING_THRESHOLD,
        )
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, before.current)
    }

    @Test
    fun `auto hide with zero delay rejected`() {
        rejected(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 0L, 16),
            ),
            ImmersiveBarRejectReason.THRESHOLD_NON_POSITIVE,
        )
    }

    @Test
    fun `auto hide with negative delay rejected`() {
        rejected(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, -1L, 16),
            ),
            ImmersiveBarRejectReason.THRESHOLD_NON_POSITIVE,
        )
    }

    @Test
    fun `auto hide with zero offset rejected`() {
        rejected(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 2000L, 0),
            ),
            ImmersiveBarRejectReason.THRESHOLD_NON_POSITIVE,
        )
    }

    @Test
    fun `auto hide with negative offset rejected`() {
        rejected(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 2000L, -8),
            ),
            ImmersiveBarRejectReason.THRESHOLD_NON_POSITIVE,
        )
    }

    // ─────────────────────────── 未知档与互斥冲突 ───────────────────────────

    @Test
    fun `unknown mode key rejected`() {
        val before = rejected(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectByKey("sideways", 2000L, 16),
            ),
            ImmersiveBarRejectReason.UNKNOWN_MODE,
        )
        assertEquals(ImmersiveBarState.Initial, before)
    }

    @Test
    fun `null mode rejected as unknown`() {
        rejected(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(null, 2000L, 16),
            ),
            ImmersiveBarRejectReason.UNKNOWN_MODE,
        )
    }

    @Test
    fun `simultaneous visible and hidden request rejected as conflict`() {
        val before = rejected(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.RequestExclusivePair(wantAlwaysVisible = true, wantAlwaysHidden = true),
            ),
            ImmersiveBarRejectReason.VISIBLE_HIDDEN_CONFLICT,
        )
        assertEquals(ImmersiveBarState.Initial, before)
    }

    @Test
    fun `exclusive pair single visible request switches to visible`() {
        var state = switched(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_HIDDEN, null, null),
            ),
        )
        state = switched(
            reduce(
                state,
                ImmersiveBarEvent.RequestExclusivePair(wantAlwaysVisible = true, wantAlwaysHidden = false),
            ),
        )

        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, state.current)
        assertNull(state.remembered)
    }

    @Test
    fun `exclusive pair neither requested rejected as unknown`() {
        rejected(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.RequestExclusivePair(wantAlwaysVisible = false, wantAlwaysHidden = false),
            ),
            ImmersiveBarRejectReason.UNKNOWN_MODE,
        )
    }

    // ─────────────────────────── 幂等与确定性 ───────────────────────────

    @Test
    fun `repeat switch to same mode is idempotent`() {
        val first = reduce(ImmersiveBarState.Initial, ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_VISIBLE, null, null))
        val second = reduce(ImmersiveBarState.Initial, ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_VISIBLE, null, null))

        assertEquals(first, second)
        val switched = switchedWithPrevious(first)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, switched.current)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, switched.previous)
        assertEquals(ImmersiveBarState.Initial, switched.state)
    }

    @Test
    fun `repeat switch to auto hide without thresholds stays idempotent`() {
        var state = switched(
            reduce(
                ImmersiveBarState.Initial,
                ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 2000L, 16),
            ),
        )
        val before = state

        state = switched(
            reduce(state, ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, null, null)),
        )

        assertEquals(before, state)
    }

    @Test
    fun `default delay anchor constant matches fallback spec`() {
        assertEquals(2000L, ImmersiveBarState.DEFAULT_AUTO_HIDE_DELAY_MILLIS)
        assertEquals(16, ImmersiveBarState.DEFAULT_SCROLL_TRIGGER_OFFSET_PX)
    }

    @Test
    fun `three modes rotate through fixed order`() {
        var state = ImmersiveBarState.Initial
        for (mode in ImmersiveBarMode.defaultOrder) {
            state = switched(
                reduce(
                    state,
                    ImmersiveBarEvent.SelectMode(mode, 2000L, 16),
                ),
            )
            assertEquals(mode, state.current)
        }
        assertEquals(
            ImmersiveBarMode.defaultOrder,
            listOf(
                ImmersiveBarMode.ALWAYS_VISIBLE,
                ImmersiveBarMode.AUTO_HIDE,
                ImmersiveBarMode.ALWAYS_HIDDEN,
            ),
        )
    }

    @Test
    fun `rejected event does not poison later accepted switch`() {
        val events = listOf(
            ImmersiveBarEvent.SelectByKey("nope", 2000L, 16),
            ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 0L, 16),
            ImmersiveBarEvent.RequestExclusivePair(true, true),
            ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_HIDDEN, null, null),
        )
        val state = ImmersiveBarMachine.reduceAll(ImmersiveBarState.Initial, events)

        assertEquals(ImmersiveBarMode.ALWAYS_HIDDEN, state.current)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, state.remembered)
    }

    @Test
    fun `empty event sequence returns initial`() {
        val state = ImmersiveBarMachine.reduceAll(ImmersiveBarState.Initial, emptyList())
        assertEquals(ImmersiveBarState.Initial, state)
    }

    @Test
    fun `large sample replay stays deterministic and within closed set`() {
        val events = buildSampleEvents(count = 200)

        val first = ImmersiveBarMachine.reduceAll(ImmersiveBarState.Initial, events)
        val second = ImmersiveBarMachine.reduceAll(ImmersiveBarState.Initial, events)

        assertEquals(first, second)
        assertTrue(ImmersiveBarMode.defaultOrder.contains(first.current))
    }

    @Test
    fun `same event sequence replay produces identical final state`() {
        val events = listOf(
            ImmersiveBarEvent.SelectMode(ImmersiveBarMode.AUTO_HIDE, 2000L, 16),
            ImmersiveBarEvent.SelectMode(ImmersiveBarMode.ALWAYS_HIDDEN, null, null),
            ImmersiveBarEvent.RestorePrevious,
            ImmersiveBarEvent.SelectByKey("auto_hide", 1500L, 12),
            ImmersiveBarEvent.RestorePrevious,
        )

        val first = ImmersiveBarMachine.reduceAll(ImmersiveBarState.Initial, events)
        val second = ImmersiveBarMachine.reduceAll(ImmersiveBarState.Initial, events)

        assertEquals(first, second)
        assertEquals(ImmersiveBarMode.ALWAYS_VISIBLE, first.current)
        assertNull(first.remembered)
    }

    /** 固定种子 LCG 生成确定性事件序列；只用于回放稳定性，不取系统时钟。 */
    private fun buildSampleEvents(count: Int): List<ImmersiveBarEvent> {
        var seed = 42L
        return List(count) { index ->
            seed = (seed * 6364136223846793005L + 1442695040888963407L) and Long.MAX_VALUE
            when (index % 5) {
                0 -> ImmersiveBarEvent.SelectMode(
                    ImmersiveBarMode.entries[(seed % ImmersiveBarMode.entries.size).toInt()],
                    2000L,
                    16,
                )
                1 -> ImmersiveBarEvent.SelectByKey(
                    ImmersiveBarMode.entries[(seed % ImmersiveBarMode.entries.size).toInt()].name,
                    1500L,
                    12,
                )
                2 -> ImmersiveBarEvent.RestorePrevious
                3 -> ImmersiveBarEvent.RequestExclusivePair(
                    wantAlwaysVisible = seed % 2 == 0L,
                    wantAlwaysHidden = seed % 3 == 0L,
                )
                else -> ImmersiveBarEvent.SelectMode(null, null, null)
            }
        }
    }
}
