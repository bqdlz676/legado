package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkStrokeSessionMachine] 纯 JVM 会话收口静态用例：覆盖提交成立、取消回滚、未起笔、
 * 空笔提交、标识空白、终态幂等、超时取消与确定性复现。
 *
 * 〔口径〕本类不编译不运行（沙箱禁编译，总纲 E8）；用例按既有 core 测试约定落 JUnit4 结构，
 * 真值留云端 CI。断言只依赖 core/ink 不可变状态与 sealed 分支，不触平台类型。
 */
class InkStrokeSessionMachineTest {

    private fun begin(pageId: String = "page-001"): StrokeSessionState =
        InkStrokeSessionMachine.transition(
            state = StrokeSessionState.Idle,
            event = StrokeSessionEvent.Begin(pageId),
        )

    private fun move(state: StrokeSessionState, x: Float, y: Float, ts: Long, pressure: Float = 0.5f) =
        InkStrokeSessionMachine.transition(
            state = state,
            event = StrokeSessionEvent.Move(x, y, ts, pressure),
        )

    @Test
    fun `commit happy path yields committed stroke carrying owner and undo record flag`() {
        var state: StrokeSessionState = begin()
        state = move(state, 10f, 10f, 0L)
        state = move(state, 14f, 10f, 20L)

        val committed = InkStrokeSessionMachine.transition(
            state = state,
            event = StrokeSessionEvent.Commit("stroke-1"),
        )

        assertTrue(committed is StrokeSessionState.Committed)
        committed as StrokeSessionState.Committed
        assertEquals("page-001", committed.ownerPageId)
        assertTrue(committed.pointCount >= 1)
        assertTrue(committed.requiresUndoRecord)
    }

    @Test
    fun `cancel discards whole draft and produces no undo record`() {
        var state: StrokeSessionState = begin()
        state = move(state, 10f, 10f, 0L)
        state = move(state, 14f, 10f, 20L)

        val drafting = state as StrokeSessionState.Drafting
        val retained = drafting.retainedCount

        val cancelled = InkStrokeSessionMachine.transition(
            state = state,
            event = StrokeSessionEvent.Cancel,
        )

        assertTrue(cancelled is StrokeSessionState.Cancelled)
        cancelled as StrokeSessionState.Cancelled
        assertEquals(retained, cancelled.discardedCount)
        assertFalse(cancelled.requiresUndoRecord)
        assertEquals(CancelReason.USER_ABORT, cancelled.reason)
    }

    @Test
    fun `cancel before begin fails with not started`() {
        val result = InkStrokeSessionMachine.transition(
            state = StrokeSessionState.Idle,
            event = StrokeSessionEvent.Cancel,
        )

        assertTrue(result is StrokeSessionState.Failed)
        result as StrokeSessionState.Failed
        assertEquals(StrokeSessionFailureReason.NOT_STARTED, result.reason)
        assertFalse(result.requiresUndoRecord)
    }

    @Test
    fun `commit empty draft fails with empty commit`() {
        val result = InkStrokeSessionMachine.transition(
            state = begin(),
            event = StrokeSessionEvent.Commit("stroke-empty"),
        )

        assertTrue(result is StrokeSessionState.Failed)
        result as StrokeSessionState.Failed
        assertEquals(StrokeSessionFailureReason.EMPTY_COMMIT, result.reason)
    }

    @Test
    fun `commit with blank stroke id fails with illegal stroke id`() {
        var state: StrokeSessionState = begin()
        state = move(state, 10f, 10f, 0L)

        val result = InkStrokeSessionMachine.transition(
            state = state,
            event = StrokeSessionEvent.Commit("   "),
        )

        assertTrue(result is StrokeSessionState.Failed)
        result as StrokeSessionState.Failed
        assertEquals(StrokeSessionFailureReason.ILLEGAL_STROKE_ID, result.reason)
    }

    @Test
    fun `terminal state re-entered by move stays unchanged`() {
        var state: StrokeSessionState = begin()
        state = move(state, 10f, 10f, 0L)
        val committed = InkStrokeSessionMachine.transition(
            state = state,
            event = StrokeSessionEvent.Commit("stroke-2"),
        )

        val afterMove = InkStrokeSessionMachine.transition(
            state = committed,
            event = StrokeSessionEvent.Move(20f, 20f, 40L, 0.5f),
        )

        assertTrue(afterMove is StrokeSessionState.Committed)
        assertEquals(committed, afterMove)
    }

    @Test
    fun `timeout rolls back draft as session timeout cancel`() {
        var state: StrokeSessionState = begin()
        state = move(state, 10f, 10f, 0L)

        val cancelled = InkStrokeSessionMachine.transition(
            state = state,
            event = StrokeSessionEvent.Timeout(3_000L),
        )

        assertTrue(cancelled is StrokeSessionState.Cancelled)
        cancelled as StrokeSessionState.Cancelled
        assertEquals(CancelReason.SESSION_TIMEOUT, cancelled.reason)
        assertFalse(cancelled.requiresUndoRecord)
    }

    @Test
    fun `identical sequences reproduce same committed result`() {
        fun runOnce(): StrokeSessionState {
            var state: StrokeSessionState = begin("page-002")
            state = move(state, 10f, 10f, 0L)
            state = move(state, 14f, 10f, 20L)
            return InkStrokeSessionMachine.transition(
                state = state,
                event = StrokeSessionEvent.Commit("stroke-3"),
            )
        }

        val first = runOnce()
        val second = runOnce()

        assertEquals(first, second)
        assertTrue(first is StrokeSessionState.Committed)
    }

    @Test
    fun `blank owner page id fails begin with illegal owner`() {
        val result = InkStrokeSessionMachine.transition(
            state = StrokeSessionState.Idle,
            event = StrokeSessionEvent.Begin("  "),
        )

        assertTrue(result is StrokeSessionState.Failed)
        result as StrokeSessionState.Failed
        assertEquals(StrokeSessionFailureReason.ILLEGAL_OWNER, result.reason)
    }
}
