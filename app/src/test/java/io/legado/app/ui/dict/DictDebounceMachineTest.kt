package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictDebounceMachine] 纯函数单测：窗口合并、到期触发、提交优先、边界拒绝与幂等收口。
 * 纯 JVM，不引平台 / 视图类型；断言打到状态类型、文本与合并计数，可失败。
 */
class DictDebounceMachineTest {

    @Test
    fun `type within window merges into waiting and resets baseline`() {
        var state: DictDebounceState = DictDebounceMachine.initial()
        state = DictDebounceMachine.reduce(state, DictDebounceEvent.Type("读"))
        state = DictDebounceMachine.reduce(state, DictDebounceEvent.Type("读书"))

        assertTrue(state is DictDebounceState.Waiting)
        val waiting = state as DictDebounceState.Waiting
        assertEquals("读书", waiting.text)
        assertEquals(2, waiting.mergedCount)
        assertEquals(0L, waiting.elapsedMs)
    }

    @Test
    fun `tick at window boundary fires last text`() {
        var state: DictDebounceState = DictDebounceMachine.Waiting("读书", mergedCount = 2, elapsedMs = 0L)

        state = DictDebounceMachine.reduce(
            state,
            DictDebounceEvent.Tick,
            elapsedMs = DictDebouncePolicy.WINDOW_MS,
        )

        assertTrue(state is DictDebounceState.Fired)
        assertEquals("读书", (state as DictDebounceState.Fired).text)
    }

    @Test
    fun `tick before window keeps waiting with baseline written back`() {
        var state: DictDebounceState = DictDebounceMachine.Waiting("读", mergedCount = 1, elapsedMs = 0L)

        state = DictDebounceMachine.reduce(state, DictDebounceEvent.Tick, elapsedMs = 120L)

        assertTrue(state is DictDebounceState.Waiting)
        assertEquals(120L, (state as DictDebounceState.Waiting).elapsedMs)
    }

    @Test
    fun `submit while waiting fires immediately and cancels window`() {
        var state: DictDebounceState = DictDebounceMachine.Waiting("读书", mergedCount = 1, elapsedMs = 40L)

        state = DictDebounceMachine.reduce(state, DictDebounceEvent.Submit)

        assertTrue(state is DictDebounceState.Submitted)
        assertEquals("读书", (state as DictDebounceState.Submitted).text)
    }

    @Test
    fun `submit on idle is rejected without pending`() {
        val state = DictDebounceMachine.reduce(DictDebounceState.Idle, DictDebounceEvent.Submit)

        assertTrue(state is DictDebounceState.Rejected)
        assertTrue(
            (state as DictDebounceState.Rejected).reason is
                DictDebounceRejectReason.SubmitWithoutPending,
        )
    }

    @Test
    fun `blank input is rejected and does not open window`() {
        val state = DictDebounceMachine.reduce(DictDebounceState.Idle, DictDebounceEvent.Type("  　"))

        assertTrue(state is DictDebounceState.Rejected)
        assertTrue(
            (state as DictDebounceState.Rejected).reason is DictDebounceRejectReason.BlankInput,
        )
    }

    @Test
    fun `negative elapsed is rejected`() {
        val state = DictDebounceMachine.reduce(
            DictDebounceState.Waiting("读", mergedCount = 1, elapsedMs = 10L),
            DictDebounceEvent.Tick,
            elapsedMs = -1L,
        )

        assertTrue(state is DictDebounceState.Rejected)
        assertTrue(
            (state as DictDebounceState.Rejected).reason is DictDebounceRejectReason.NegativeElapsed,
        )
    }

    @Test
    fun `elapsed regression is rejected`() {
        val state = DictDebounceMachine.reduce(
            DictDebounceState.Waiting("读", mergedCount = 1, elapsedMs = 80L),
            DictDebounceEvent.Tick,
            elapsedMs = 40L,
        )

        assertTrue(state is DictDebounceState.Rejected)
        assertTrue(
            (state as DictDebounceState.Rejected).reason is
                DictDebounceRejectReason.ElapsedRegressed,
        )
    }

    @Test
    fun `fired state does not refire on later tick`() {
        var state: DictDebounceState = DictDebounceState.Fired("读书", mergedCount = 2)

        state = DictDebounceMachine.reduce(state, DictDebounceEvent.Tick, elapsedMs = 300L)

        assertTrue(state is DictDebounceState.Fired)
    }

    @Test
    fun `non positive window is rejected before event branch`() {
        val state = DictDebounceMachine.reduce(
            DictDebounceState.Idle,
            DictDebounceEvent.Type("读"),
            windowMs = 0L,
        )

        assertTrue(state is DictDebounceState.Rejected)
        assertTrue(
            (state as DictDebounceState.Rejected).reason is
                DictDebounceRejectReason.NonPositiveWindow,
        )
    }
}
