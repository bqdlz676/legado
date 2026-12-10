package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LinkJumpMachine] 释义内互链跳转返回栈单测：逐 sealed 分支与边界推演首跳、二跳、三层栈、
 * 返回一层、返回至根、根处返回不环绕、同词条重复拒绝、超深拒绝、空键 / 负锚点 / 超长 / 栈空返回
 * 拒绝、幂等、一跳一返还原、返回次序、大样本抽样与确定序。
 * 纯 JVM，不引平台 / 视图类型；断言都打到状态类型、层栈序列、当前层、原因码与标记位，可失败。
 */
class LinkJumpMachineTest {

    /** 跳转助手：把 [key]（锚点偏移 [offset]）跳转入 [state] 并返回迁移后状态。 */
    private fun jump(state: LinkJumpState, key: String, offset: Int = 0): LinkJumpState =
        LinkJumpMachine.reduce(state, LinkJumpEvent.Jump(key, offset))

    /** 返回助手：在 [state] 上触发一次出栈返回。 */
    private fun back(state: LinkJumpState): LinkJumpState =
        LinkJumpMachine.reduce(state, LinkJumpEvent.Return)

    @Test
    fun `initial state is at root with idle direction and empty stack`() {
        val state = LinkJumpState.Initial

        assertTrue(state is LinkJumpState.AtRoot)
        assertEquals(LinkJumpDirection.IDLE, (state as LinkJumpState.AtRoot).direction)
        assertEquals(emptyList<LinkJumpEntry>(), state.entries)
        assertEquals(0, state.depth)
        assertEquals(LinkJumpReasonCode.AT_ROOT, state.reasonCode)
    }

    @Test
    fun `first jump lands jumped with current entry and depth one`() {
        val state = jump(LinkJumpState.Initial, "落文", 12)

        assertTrue(state is LinkJumpState.Jumped)
        val jumped = state as LinkJumpState.Jumped
        assertEquals(1, jumped.depth)
        assertEquals("落文", jumped.current.termKey)
        assertEquals(12, jumped.current.anchorOffset)
        assertEquals(jumped.current, jumped.entries.last())
        assertEquals(LinkJumpReasonCode.JUMPED, jumped.reasonCode)
    }

    @Test
    fun `second jump keeps root first and newest on top`() {
        val two = jump(jump(LinkJumpState.Initial, "落文", 3), "词条", 8)

        assertTrue(two is LinkJumpState.Jumped)
        assertEquals(listOf("落文", "词条"), two.entries.map { it.termKey })
        assertEquals(2, two.depth)
        assertEquals(8, (two as LinkJumpState.Jumped).current.anchorOffset)
    }

    @Test
    fun `three layer jump stacks root middle top in order`() {
        val three = jump(jump(jump(LinkJumpState.Initial, "甲", 1), "乙", 2), "丙", 3)

        assertEquals(3, three.depth)
        assertEquals(listOf("甲", "乙", "丙"), three.entries.map { it.termKey })
        assertEquals(listOf(1, 2, 3), three.entries.map { it.anchorOffset })
    }

    @Test
    fun `return one layer restores upper entry and pops one`() {
        val two = jump(jump(LinkJumpState.Initial, "落文", 3), "词条", 8)

        val state = back(two)

        assertTrue(state is LinkJumpState.Returned)
        val returned = state as LinkJumpState.Returned
        assertEquals(1, returned.depth)
        assertEquals("落文", returned.restored.termKey)
        assertEquals(3, returned.restored.anchorOffset)
        assertEquals(1, returned.poppedCount)
        assertEquals(listOf("落文"), returned.entries.map { it.termKey })
    }

    @Test
    fun `return all the way back to root reaches at root`() {
        val two = jump(jump(LinkJumpState.Initial, "落文", 3), "词条", 8)
        val backOnce = back(two)

        val state = back(backOnce)

        assertTrue(state is LinkJumpState.AtRoot)
        assertEquals(LinkJumpDirection.BACK, (state as LinkJumpState.AtRoot).direction)
        assertEquals(emptyList<LinkJumpEntry>(), state.entries)
        assertEquals(0, state.depth)
    }

    @Test
    fun `return at root boundary rejects empty stack back without wrapping`() {
        val state = back(LinkJumpState.Initial)

        assertTrue(state is LinkJumpState.Rejected)
        val rejected = state as LinkJumpState.Rejected
        assertEquals(LinkJumpRejectReason.EMPTY_STACK_BACK, rejected.reason)
        assertTrue(rejected.previous is LinkJumpState.AtRoot)
        assertEquals(emptyList<LinkJumpEntry>(), rejected.entries)
        assertEquals(-1, rejected.rejectedAnchor)

        val again = back(state)
        assertTrue(again is LinkJumpState.Rejected)
        assertEquals(LinkJumpRejectReason.EMPTY_STACK_BACK, (again as LinkJumpState.Rejected).reason)
        assertTrue(again.previous is LinkJumpState.AtRoot)
        assertEquals(0, again.depth)
    }

    @Test
    fun `duplicate current term rejected without second layer`() {
        val first = jump(LinkJumpState.Initial, "落文", 5)

        val state = jump(first, "落文", 9)

        assertTrue(state is LinkJumpState.Rejected)
        val rejected = state as LinkJumpState.Rejected
        assertEquals(LinkJumpRejectReason.DUPLICATE_TERM, rejected.reason)
        assertEquals(1, rejected.depth)
        assertEquals(listOf("落文"), rejected.entries.map { it.termKey })
        assertTrue(rejected.previous is LinkJumpState.Jumped)
    }

    @Test
    fun `duplicate term anywhere in stack rejected without duplicate layer`() {
        val three = jump(jump(jump(LinkJumpState.Initial, "甲", 1), "乙", 2), "丙", 3)
        val backOnce = back(three)

        val state = jump(backOnce, "甲", 4)

        assertTrue(state is LinkJumpState.Rejected)
        assertEquals(LinkJumpRejectReason.DUPLICATE_TERM, (state as LinkJumpState.Rejected).reason)
        assertEquals(2, state.depth)
        assertEquals(listOf("甲", "乙"), state.entries.map { it.termKey })
    }

    @Test
    fun `jump beyond depth limit rejected and keeps existing stack`() {
        var state: LinkJumpState = LinkJumpState.Initial
        for (i in 1..LinkJumpLimits.MAX_DEPTH) {
            state = jump(state, "w$i", i)
        }
        assertEquals(LinkJumpLimits.MAX_DEPTH, state.depth)

        val rejected = jump(state, "overflow", 99)

        assertTrue(rejected is LinkJumpState.Rejected)
        val reason = (rejected as LinkJumpState.Rejected).reason
        assertEquals(LinkJumpRejectReason.DEPTH_EXCEEDED, reason)
        assertEquals(LinkJumpLimits.MAX_DEPTH, rejected.depth)
        assertEquals("w${LinkJumpLimits.MAX_DEPTH}", rejected.entries.last().termKey)
    }

    @Test
    fun `blank term key rejected empty`() {
        val state = jump(LinkJumpState.Initial, "   ")

        assertTrue(state is LinkJumpState.Rejected)
        val rejected = state as LinkJumpState.Rejected
        assertEquals(LinkJumpRejectReason.EMPTY_KEY, rejected.reason)
        assertEquals(0, rejected.depth)
        assertTrue(rejected.previous is LinkJumpState.AtRoot)
    }

    @Test
    fun `mixed whitespace term key rejected empty`() {
        val state = jump(LinkJumpState.Initial, "\t \n ")

        assertTrue(state is LinkJumpState.Rejected)
        assertEquals(LinkJumpRejectReason.EMPTY_KEY, (state as LinkJumpState.Rejected).reason)
    }

    @Test
    fun `negative anchor offset rejected`() {
        val state = jump(LinkJumpState.Initial, "落文", -1)

        assertTrue(state is LinkJumpState.Rejected)
        val rejected = state as LinkJumpState.Rejected
        assertEquals(LinkJumpRejectReason.NEGATIVE_ANCHOR, rejected.reason)
        assertEquals(-1, rejected.rejectedAnchor)
        assertEquals(0, rejected.depth)
    }

    @Test
    fun `overlong term key rejected too long and preserves snapshot`() {
        val seeded = jump(jump(LinkJumpState.Initial, "落文", 3), "词条", 8)
        val overlong = "x".repeat(LinkJumpLimits.MAX_KEY_LENGTH + 1)

        val state = jump(seeded, overlong, 0)

        assertTrue(state is LinkJumpState.Rejected)
        val rejected = state as LinkJumpState.Rejected
        assertEquals(LinkJumpRejectReason.KEY_TOO_LONG, rejected.reason)
        assertEquals(overlong, rejected.rejectedKey)
        assertEquals(2, rejected.previous.depth)
    }

    @Test
    fun `empty stack return rejected`() {
        val state = back(LinkJumpState.Initial)

        assertTrue(state is LinkJumpState.Rejected)
        assertEquals(LinkJumpRejectReason.EMPTY_STACK_BACK, (state as LinkJumpState.Rejected).reason)
    }

    @Test
    fun `repeated duplicate rejection does not stack snapshot`() {
        val first = jump(LinkJumpState.Initial, "落文", 5)
        val second = jump(first, "落文", 6)
        val third = jump(second, "落文", 7)

        assertTrue(third is LinkJumpState.Rejected)
        val rejected = third as LinkJumpState.Rejected
        assertEquals(LinkJumpRejectReason.DUPLICATE_TERM, rejected.reason)
        assertTrue(rejected.previous is LinkJumpState.Jumped)
        assertEquals(1, rejected.previous.depth)
    }

    @Test
    fun `same state and event twice yields identical result`() {
        val seeded = jump(jump(LinkJumpState.Initial, "甲", 1), "乙", 2)

        val first = back(seeded)
        val second = back(seeded)

        assertEquals(first::class, second::class)
        assertEquals(first.entries, second.entries)
        assertEquals(first.depth, second.depth)
        if (first is LinkJumpState.Returned && second is LinkJumpState.Returned) {
            assertEquals(first.restored, second.restored)
            assertEquals(first.poppedCount, second.poppedCount)
        }
    }

    @Test
    fun `one jump one return restores root stack`() {
        val jumped = jump(LinkJumpState.Initial, "落文", 4)

        val state = back(jumped)

        assertTrue(state is LinkJumpState.AtRoot)
        assertEquals(LinkJumpDirection.BACK, (state as LinkJumpState.AtRoot).direction)
        assertEquals(emptyList<LinkJumpEntry>(), state.entries)
    }

    @Test
    fun `return sequence follows LIFO order after interleaved jumps`() {
        val three = jump(jump(jump(LinkJumpState.Initial, "甲", 1), "乙", 2), "丙", 3)

        val backOnce = back(three)
        val backTwice = back(backOnce)

        assertTrue(backOnce is LinkJumpState.Returned)
        assertEquals("乙", (backOnce as LinkJumpState.Returned).restored.termKey)
        assertEquals(listOf("甲", "乙"), backOnce.entries.map { it.termKey })
        assertTrue(backTwice is LinkJumpState.Returned)
        assertEquals("甲", (backTwice as LinkJumpState.Returned).restored.termKey)
        assertEquals(listOf("甲"), backTwice.entries.map { it.termKey })
    }

    @Test
    fun `large sample up to limit keeps stable stack and sampled entries`() {
        var state: LinkJumpState = LinkJumpState.Initial
        for (i in 1..LinkJumpLimits.MAX_DEPTH) {
            state = jump(state, "term$i", i * 10)
        }

        assertEquals(LinkJumpLimits.MAX_DEPTH, state.depth)
        assertEquals("term1", state.entries.first().termKey)
        assertEquals(10, state.entries.first().anchorOffset)
        assertEquals("term${LinkJumpLimits.MAX_DEPTH}", state.entries.last().termKey)
        assertEquals(LinkJumpLimits.MAX_DEPTH * 10, state.entries.last().anchorOffset)
        assertEquals(
            (1..LinkJumpLimits.MAX_DEPTH).map { "term$it" },
            state.entries.map { it.termKey },
        )
    }

    @Test
    fun `two independent runs produce deterministic entry order`() {
        fun run(): List<LinkJumpEntry> {
            var state: LinkJumpState = LinkJumpState.Initial
            state = jump(state, "山", 1)
            state = jump(state, "水", 2)
            state = back(state)
            state = jump(state, "田", 3)
            return state.entries
        }

        val first = run()
        val second = run()

        assertEquals(first, second)
        assertEquals(listOf("山", "田"), first.map { it.termKey })
        assertEquals(listOf(1, 3), first.map { it.anchorOffset })
    }

    @Test
    fun `normalize trims and collapses internal whitespace in stored key`() {
        val state = jump(LinkJumpState.Initial, "  落  文  ", 0)

        assertTrue(state is LinkJumpState.Jumped)
        assertEquals("落 文", (state as LinkJumpState.Jumped).current.termKey)
    }

    @Test
    fun `jump after root return starts fresh without old layers`() {
        val two = jump(jump(LinkJumpState.Initial, "甲", 1), "乙", 2)
        val rooted = back(back(two))

        val state = jump(rooted, "丙", 5)

        assertTrue(state is LinkJumpState.Jumped)
        assertEquals(listOf("丙"), state.entries.map { it.termKey })
        assertFalse(state.entries.map { it.termKey }.contains("甲"))
        assertFalse(state.entries.map { it.termKey }.contains("乙"))
    }
}
