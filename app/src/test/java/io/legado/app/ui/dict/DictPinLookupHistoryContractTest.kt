package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LookupHistoryStack] 决策表回归 pin 件（WB214）：只钉既有行为，不引入新语义（W22）。
 *
 * 被 pin 生产件：app/src/main/java/io/legado/app/ui/dict/LookupHistoryStack.kt
 * 既有等价测试：LookupHistoryStackTest.kt（压栈 / 去重移顶 / 超深丢最旧 / 回退前进 /
 * 截断前向 / 空 / 超长 / 重复拒绝 / 清空幂等已覆盖）；本件只补未钉分支与边界钉点。
 * 纯 JVM，只用公开签名，不反射私有成员。
 */
class DictPinLookupHistoryContractTest {

    /** 压栈助手：把 [word] 压入 [state] 并返回迁移后状态。 */
    private fun push(state: LookupHistoryState, word: String): LookupHistoryState =
        LookupHistoryStack.reduce(state, LookupHistoryEvent.Push(word))

    @Test
    fun `back on empty history keeps empty unchanged`() {
        // 被 pin：LookupHistoryStack.kt:87（空栈 / 游标 <0 原样返回）
        val state = LookupHistoryStack.reduce(LookupHistoryState.Empty, LookupHistoryEvent.Back)

        assertTrue(state is LookupHistoryState.Empty)
        assertEquals(emptyList<String>(), state.entries)
        assertEquals(-1, state.cursor)
    }

    @Test
    fun `forward on empty history keeps empty unchanged`() {
        // 被 pin：LookupHistoryStack.kt:95（空栈 / 游标 <=0 原样返回）
        val state = LookupHistoryStack.reduce(LookupHistoryState.Empty, LookupHistoryEvent.Forward)

        assertTrue(state is LookupHistoryState.Empty)
        assertEquals(-1, state.cursor)
    }

    @Test
    fun `word at exact max word length is accepted`() {
        // 被 pin：LookupHistoryStack.kt:49（仅 > MAX_WORD_LENGTH 拒绝；等长边界放行）
        // 阈值沿用既有实现，不新增口径：MAX_WORD_LENGTH 回源 DictLookupState.kt:77（取值 60）
        val atLimit = "x".repeat(LookupHistoryLimits.MAX_WORD_LENGTH)

        val state = push(LookupHistoryState.Empty, atLimit)

        assertTrue(state is LookupHistoryState.Active)
        assertEquals(1, state.entries.size)
        assertEquals(0, state.cursor)
    }

    @Test
    fun `duplicate of older cursor entry after back is rejected`() {
        // 被 pin：LookupHistoryStack.kt:59-65（游标所在词条完全相同 → DUPLICATE，幂等无操作）
        val two = push(push(LookupHistoryState.Empty, "甲"), "乙")
        val backed = LookupHistoryStack.reduce(two, LookupHistoryEvent.Back)

        val state = push(backed, "甲")

        assertTrue(state is LookupHistoryState.Rejected)
        val rejected = state as LookupHistoryState.Rejected
        assertEquals(LookupHistoryRejectReason.DUPLICATE, rejected.reason)
        assertTrue(rejected.previous is LookupHistoryState.Active)
        assertEquals(listOf("乙", "甲"), rejected.previous.entries)
    }

    @Test
    fun `second reject unwraps prior snapshot instead of stacking reject`() {
        // 被 pin：LookupHistoryStack.kt:116（当前已是拒绝态时回读其前一快照，不叠拒态）
        val seeded = push(push(LookupHistoryState.Empty, "甲"), "乙")
        val overlong = "y".repeat(LookupHistoryLimits.MAX_WORD_LENGTH + 1)

        val firstReject = push(seeded, overlong)
        assertTrue(firstReject is LookupHistoryState.Rejected)
        val secondReject = push(firstReject, overlong)

        assertTrue(secondReject is LookupHistoryState.Rejected)
        val rejected = secondReject as LookupHistoryState.Rejected
        assertTrue(rejected.previous is LookupHistoryState.Active)
        assertEquals(listOf("乙", "甲"), rejected.previous.entries)
    }

    @Test
    fun `clear from rejected state returns empty history`() {
        // 被 pin：LookupHistoryStack.kt:38（Clear 路由恒落 LookupHistoryState.Empty）
        val seeded = push(LookupHistoryState.Empty, "甲")
        val rejected = push(seeded, "   ")

        val state = LookupHistoryStack.reduce(rejected, LookupHistoryEvent.Clear)

        assertTrue(state is LookupHistoryState.Empty)
        assertEquals(-1, state.cursor)
    }

    @Test
    fun `normalize collapses tabs and newlines inside word`() {
        // 被 pin：LookupHistoryStack.kt:129（裁首尾空白，内部连续空白压成单个空格）
        val state = push(LookupHistoryState.Empty, "\t落\n 文 ")

        assertEquals(listOf("落 文"), state.entries)
        assertEquals(0, state.cursor)
    }
}
