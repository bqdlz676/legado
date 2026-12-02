package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LookupHistoryStack] 导航历史环形栈单测：逐 sealed 分支与边界推演压栈、去重移顶、超深
 * 丢最旧、回退 / 前进、边界钳住、回退后压栈截断前向、空 / 超长 / 重复拒绝、清空与幂等。
 * 纯 JVM，不引平台 / 视图类型；断言都打到状态类型、条目序列、游标、原因码与标记位，可失败。
 */
class LookupHistoryStackTest {

    /** 压栈助手：把 [word] 压入 [state] 并返回迁移后状态。 */
    private fun push(state: LookupHistoryState, word: String): LookupHistoryState =
        LookupHistoryStack.reduce(state, LookupHistoryEvent.Push(word))

    @Test
    fun `empty state carries no entries and cursor minus one`() {
        val state = LookupHistoryState.Empty

        assertTrue(state is LookupHistoryState.Empty)
        assertEquals(emptyList<String>(), state.entries)
        assertEquals(-1, state.cursor)
        assertEquals(LookupHistoryReasonCode.EMPTY, state.reasonCode)
        assertFalse(state.canBack)
        assertFalse(state.canForward)
    }

    @Test
    fun `push word puts it on top with cursor zero`() {
        val state = push(LookupHistoryState.Empty, "苹果")

        assertTrue(state is LookupHistoryState.Active)
        assertEquals(listOf("苹果"), state.entries)
        assertEquals(0, state.cursor)
        assertFalse(state.canBack)
        assertFalse(state.canForward)
    }

    @Test
    fun `push second word keeps newest first`() {
        val state = push(push(LookupHistoryState.Empty, "苹果"), "香蕉")

        assertEquals(listOf("香蕉", "苹果"), state.entries)
        assertEquals(0, state.cursor)
        assertTrue(state.canBack)
        assertFalse(state.canForward)
    }

    @Test
    fun `dedupe moves existing older word to top without duplicating`() {
        val state = push(push(push(LookupHistoryState.Empty, "苹果"), "香蕉"), "苹果")

        assertEquals(listOf("苹果", "香蕉"), state.entries)
        assertEquals(0, state.cursor)
        assertEquals(2, state.entries.size)
    }

    @Test
    fun `duplicate current top rejected as duplicate`() {
        val first = push(LookupHistoryState.Empty, "苹果")
        val state = push(first, "苹果")

        assertTrue(state is LookupHistoryState.Rejected)
        assertEquals(LookupHistoryRejectReason.DUPLICATE, (state as LookupHistoryState.Rejected).reason)
        assertEquals(listOf("苹果"), state.entries)
        assertEquals(0, state.cursor)
        assertTrue(state.previous is LookupHistoryState.Active)
    }

    @Test
    fun `state reaches full at depth limit`() {
        var state: LookupHistoryState = LookupHistoryState.Empty
        for (i in 1..LookupHistoryLimits.MAX_DEPTH) {
            state = push(state, "w$i")
        }

        assertTrue(state is LookupHistoryState.Full)
        assertEquals(LookupHistoryLimits.MAX_DEPTH, state.entries.size)
        assertEquals(LookupHistoryReasonCode.FULL, state.reasonCode)
        assertEquals("w${LookupHistoryLimits.MAX_DEPTH}", state.entries.first())
    }

    @Test
    fun `beyond depth limit drops oldest entry and keeps newest`() {
        var state: LookupHistoryState = LookupHistoryState.Empty
        for (i in 1..LookupHistoryLimits.MAX_DEPTH + 1) {
            state = push(state, "w$i")
        }

        assertEquals(LookupHistoryLimits.MAX_DEPTH, state.entries.size)
        assertTrue(state is LookupHistoryState.Full)
        assertEquals("w${LookupHistoryLimits.MAX_DEPTH + 1}", state.entries.first())
        assertEquals("w2", state.entries.last())
        assertFalse(state.entries.contains("w1"))
    }

    @Test
    fun `full state drops oldest on next push after limit`() {
        var state: LookupHistoryState = LookupHistoryState.Empty
        for (i in 1..LookupHistoryLimits.MAX_DEPTH) {
            state = push(state, "w$i")
        }
        state = push(state, "extra")

        assertEquals(LookupHistoryLimits.MAX_DEPTH, state.entries.size)
        assertEquals("extra", state.entries.first())
        assertFalse(state.entries.contains("w1"))
        assertEquals("w2", state.entries.last())
    }

    @Test
    fun `back moves cursor toward older entry`() {
        val two = push(push(LookupHistoryState.Empty, "苹果"), "香蕉")

        val state = LookupHistoryStack.reduce(two, LookupHistoryEvent.Back)

        assertEquals(1, state.cursor)
        assertEquals("苹果", state.entries[state.cursor])
        assertFalse(state.canBack)
        assertTrue(state.canForward)
    }

    @Test
    fun `forward moves cursor back toward newer entry`() {
        val two = push(push(LookupHistoryState.Empty, "苹果"), "香蕉")
        val backed = LookupHistoryStack.reduce(two, LookupHistoryEvent.Back)

        val state = LookupHistoryStack.reduce(backed, LookupHistoryEvent.Forward)

        assertEquals(0, state.cursor)
        assertEquals("香蕉", state.entries[state.cursor])
        assertTrue(state.canBack)
        assertFalse(state.canForward)
    }

    @Test
    fun `back at oldest boundary does not cross index`() {
        val two = push(push(LookupHistoryState.Empty, "苹果"), "香蕉")
        val backed = LookupHistoryStack.reduce(two, LookupHistoryEvent.Back)

        val state = LookupHistoryStack.reduce(backed, LookupHistoryEvent.Back)

        assertEquals(1, state.cursor)
        assertEquals("苹果", state.entries[state.cursor])
    }

    @Test
    fun `forward at top boundary does not cross below zero`() {
        val two = push(push(LookupHistoryState.Empty, "苹果"), "香蕉")

        val state = LookupHistoryStack.reduce(two, LookupHistoryEvent.Forward)

        assertEquals(0, state.cursor)
        assertEquals("香蕉", state.entries[state.cursor])
    }

    @Test
    fun `push after back truncates forward history`() {
        val two = push(push(LookupHistoryState.Empty, "苹果"), "香蕉")
        val backed = LookupHistoryStack.reduce(two, LookupHistoryEvent.Back)

        val state = push(backed, "橙子")

        assertEquals(listOf("橙子", "苹果"), state.entries)
        assertEquals(0, state.cursor)
        assertFalse(state.entries.contains("香蕉"))
    }

    @Test
    fun `blank word rejected empty`() {
        val state = push(LookupHistoryState.Empty, "   ")

        assertTrue(state is LookupHistoryState.Rejected)
        assertEquals(LookupHistoryRejectReason.EMPTY, (state as LookupHistoryState.Rejected).reason)
        assertEquals(emptyList<String>(), state.entries)
        assertTrue(state.previous is LookupHistoryState.Empty)
    }

    @Test
    fun `mixed whitespace rejected empty`() {
        val state = push(LookupHistoryState.Empty, "\t \n ")

        assertTrue(state is LookupHistoryState.Rejected)
        assertEquals(LookupHistoryRejectReason.EMPTY, (state as LookupHistoryState.Rejected).reason)
    }

    @Test
    fun `overlong word rejected too long and preserves snapshot`() {
        val seeded = push(push(LookupHistoryState.Empty, "苹果"), "香蕉")
        val overlong = "x".repeat(LookupHistoryLimits.MAX_WORD_LENGTH + 1)

        val state = push(seeded, overlong)

        assertTrue(state is LookupHistoryState.Rejected)
        val rejected = state as LookupHistoryState.Rejected
        assertEquals(LookupHistoryRejectReason.TOO_LONG, rejected.reason)
        assertEquals(listOf("香蕉", "苹果"), rejected.previous.entries)
        assertEquals(overlong, rejected.rejectedWord)
    }

    @Test
    fun `clear returns empty history`() {
        val two = push(push(LookupHistoryState.Empty, "苹果"), "香蕉")

        val state = LookupHistoryStack.reduce(two, LookupHistoryEvent.Clear)

        assertTrue(state is LookupHistoryState.Empty)
        assertEquals(emptyList<String>(), state.entries)
        assertEquals(-1, state.cursor)
    }

    @Test
    fun `push after clear starts fresh without old history`() {
        val two = push(push(LookupHistoryState.Empty, "苹果"), "香蕉")
        val cleared = LookupHistoryStack.reduce(two, LookupHistoryEvent.Clear)

        val state = push(cleared, "梨")

        assertEquals(listOf("梨"), state.entries)
        assertFalse(state.entries.contains("苹果"))
        assertFalse(state.entries.contains("香蕉"))
    }

    @Test
    fun `repeated clear is idempotent`() {
        val cleared = LookupHistoryStack.reduce(LookupHistoryState.Empty, LookupHistoryEvent.Clear)
        val state = LookupHistoryStack.reduce(cleared, LookupHistoryEvent.Clear)

        assertTrue(state is LookupHistoryState.Empty)
        assertEquals(-1, state.cursor)
    }

    @Test
    fun `same input repeated twice stays rejected duplicate without stacking snapshot`() {
        val first = push(LookupHistoryState.Empty, "苹果")
        val second = push(first, "苹果")
        val third = push(second, "苹果")

        assertTrue(third is LookupHistoryState.Rejected)
        val rejected = third as LookupHistoryState.Rejected
        assertEquals(LookupHistoryRejectReason.DUPLICATE, rejected.reason)
        assertTrue(rejected.previous is LookupHistoryState.Active)
        assertEquals(1, rejected.previous.entries.size)
    }

    @Test
    fun `single entry back and forward stay in place`() {
        val one = push(LookupHistoryState.Empty, "苹果")

        val backed = LookupHistoryStack.reduce(one, LookupHistoryEvent.Back)
        val forwarded = LookupHistoryStack.reduce(backed, LookupHistoryEvent.Forward)

        assertEquals(0, backed.cursor)
        assertEquals(0, forwarded.cursor)
        assertEquals(listOf("苹果"), forwarded.entries)
    }

    @Test
    fun `interleaved back forward round trip`() {
        val three = push(push(push(LookupHistoryState.Empty, "甲"), "乙"), "丙")

        val backOnce = LookupHistoryStack.reduce(three, LookupHistoryEvent.Back)
        val backTwice = LookupHistoryStack.reduce(backOnce, LookupHistoryEvent.Back)
        val forwardOnce = LookupHistoryStack.reduce(backTwice, LookupHistoryEvent.Forward)
        val forwardTwice = LookupHistoryStack.reduce(forwardOnce, LookupHistoryEvent.Forward)

        assertEquals(1, backOnce.cursor)
        assertEquals(2, backTwice.cursor)
        assertEquals("甲", backTwice.entries[backTwice.cursor])
        assertEquals(1, forwardOnce.cursor)
        assertEquals("乙", forwardOnce.entries[forwardOnce.cursor])
        assertEquals(0, forwardTwice.cursor)
        assertEquals("丙", forwardTwice.entries[forwardTwice.cursor])
    }

    @Test
    fun `dedupe after back removes older occurrence and drops forward segment`() {
        val three = push(push(push(LookupHistoryState.Empty, "甲"), "乙"), "丙")
        val backed = LookupHistoryStack.reduce(three, LookupHistoryEvent.Back)

        val state = push(backed, "甲")

        assertEquals(listOf("甲", "乙"), state.entries)
        assertEquals(0, state.cursor)
        assertFalse(state.entries.contains("丙"))
    }

    @Test
    fun `normalize trims and collapses internal whitespace`() {
        val state = push(LookupHistoryState.Empty, "  落  文  ")

        assertEquals(listOf("落 文"), state.entries)
        assertEquals(0, state.cursor)
    }

    @Test
    fun `rejected overlong on fresh empty keeps empty snapshot`() {
        val overlong = "y".repeat(LookupHistoryLimits.MAX_WORD_LENGTH + 1)

        val state = push(LookupHistoryState.Empty, overlong)

        assertTrue(state is LookupHistoryState.Rejected)
        val rejected = state as LookupHistoryState.Rejected
        assertEquals(LookupHistoryRejectReason.TOO_LONG, rejected.reason)
        assertTrue(rejected.previous is LookupHistoryState.Empty)
        assertEquals(emptyList<String>(), rejected.entries)
    }
}
