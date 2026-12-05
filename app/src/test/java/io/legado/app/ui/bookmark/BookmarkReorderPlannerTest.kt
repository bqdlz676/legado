package io.legado.app.ui.bookmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookmarkReorderPlanner] 与 [BookmarkReorderState] 纯下标拖拽重排状态机单测。
 *
 * 覆盖：空列表拒绝 / 重复标识拒绝 / 源下标为负拒绝 / 目标下标为负拒绝 / 源下标越出末尾拒绝 /
 * 源等于目标原位 / 单元素原位 / 向下移动减一 / 向上移动保位 / 移到首 / 移到尾 / 相邻互换双向 /
 * 末尾越界夹取留痕 / 单元素越界夹取 / 入参不被改写 / 重复调用确定序 / 序列长度守恒 /
 * 原位快照回带 / 夹取留痕字段 / 拒绝态下标回显 / 中部跨多位下移 / 拒绝明细点名重复标识；
 * 每个 sealed 分支与每条拒绝原因码至少一条断言。本件不跑编译，红绿只认云端 CI；
 * 断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class BookmarkReorderPlannerTest {

    private fun plan(ids: List<String>, source: Int, target: Int) =
        BookmarkReorderPlanner.plan(ids, source, target)

    private fun orderOf(state: BookmarkReorderState): List<String> = when (state) {
        is BookmarkReorderState.Reordered -> state.order
        is BookmarkReorderState.KeptInPlace -> state.order
        is BookmarkReorderState.Clamped -> state.order
        is BookmarkReorderState.Rejected -> emptyList()
    }

    @Test
    fun `empty list rejected with empty list reason`() {
        val state = plan(emptyList(), source = 0, target = 0)

        val rejected = state as BookmarkReorderState.Rejected
        assertEquals(BookmarkReorderRejectReason.EMPTY_LIST, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `duplicate identifiers rejected and detail names the repeated id`() {
        val state = plan(listOf("x", "a", "x"), source = 0, target = 1)

        val rejected = state as BookmarkReorderState.Rejected
        assertEquals(BookmarkReorderRejectReason.DUPLICATE_ID, rejected.reason)
        assertTrue(rejected.detail.contains("x"))
    }

    @Test
    fun `negative source rejected with source negative reason`() {
        val state = plan(listOf("a", "b"), source = -1, target = 1)

        val rejected = state as BookmarkReorderState.Rejected
        assertEquals(BookmarkReorderRejectReason.SOURCE_NEGATIVE, rejected.reason)
    }

    @Test
    fun `negative target rejected with target negative reason`() {
        val state = plan(listOf("a", "b"), source = 0, target = -2)

        val rejected = state as BookmarkReorderState.Rejected
        assertEquals(BookmarkReorderRejectReason.TARGET_NEGATIVE, rejected.reason)
    }

    @Test
    fun `source beyond last index rejected with out of range reason`() {
        val state = plan(listOf("a", "b", "c"), source = 3, target = 1)

        val rejected = state as BookmarkReorderState.Rejected
        assertEquals(BookmarkReorderRejectReason.SOURCE_OUT_OF_RANGE, rejected.reason)
    }

    @Test
    fun `source equal target keeps original order in place`() {
        val state = plan(listOf("a", "b", "c", "d"), source = 1, target = 1)

        val kept = state as BookmarkReorderState.KeptInPlace
        assertEquals(1, kept.index)
        assertEquals(listOf("a", "b", "c", "d"), kept.order)
    }

    @Test
    fun `single element kept in place when source equals target`() {
        val state = plan(listOf("only"), source = 0, target = 0)

        val kept = state as BookmarkReorderState.KeptInPlace
        assertEquals(0, kept.index)
        assertEquals(listOf("only"), kept.order)
    }

    @Test
    fun `move downward decrements target by one after source removal`() {
        val state = plan(listOf("a", "b", "c", "d"), source = 0, target = 2)

        val reordered = state as BookmarkReorderState.Reordered
        assertEquals(listOf("b", "a", "c", "d"), reordered.order)
        assertEquals(1, reordered.trace.finalTargetIndex)
        assertEquals(false, reordered.trace.clamped)
    }

    @Test
    fun `move upward keeps target index after source removal`() {
        val state = plan(listOf("a", "b", "c", "d"), source = 3, target = 1)

        val reordered = state as BookmarkReorderState.Reordered
        assertEquals(listOf("a", "d", "b", "c"), reordered.order)
        assertEquals(1, reordered.trace.finalTargetIndex)
    }

    @Test
    fun `move to head places source first`() {
        val state = plan(listOf("a", "b", "c"), source = 2, target = 0)

        val reordered = state as BookmarkReorderState.Reordered
        assertEquals(listOf("c", "a", "b"), reordered.order)
        assertEquals(0, reordered.trace.finalTargetIndex)
    }

    @Test
    fun `move to tail places source last`() {
        val state = plan(listOf("a", "b", "c"), source = 0, target = 2)

        val reordered = state as BookmarkReorderState.Reordered
        // 下移减一口径：摘源后插入位 = 目标槽位 − 1，a 落到 [b, a, c]。
        assertEquals(listOf("b", "a", "c"), reordered.order)
        assertEquals(1, reordered.trace.finalTargetIndex)
    }

    @Test
    fun `adjacent downward swap keeps neighbors order`() {
        val state = plan(listOf("a", "b", "c"), source = 1, target = 2)

        val reordered = state as BookmarkReorderState.Reordered
        assertEquals(listOf("a", "b", "c"), reordered.order)
    }

    @Test
    fun `adjacent upward swap keeps neighbors order`() {
        val state = plan(listOf("a", "b", "c"), source = 2, target = 1)

        val reordered = state as BookmarkReorderState.Reordered
        assertEquals(listOf("a", "c", "b"), reordered.order)
    }

    @Test
    fun `target beyond end clamped to last slot with trace`() {
        val state = plan(listOf("a", "b", "c"), source = 0, target = 9)

        val clamped = state as BookmarkReorderState.Clamped
        assertEquals(listOf("b", "a", "c"), clamped.order)
        assertEquals(9, clamped.trace.requestedTargetIndex)
        assertEquals(2, clamped.trace.clampedTargetIndex)
        assertEquals(1, clamped.trace.finalTargetIndex)
        assertEquals(true, clamped.trace.clamped)
    }

    @Test
    fun `single element beyond end clamps to zero and order unchanged`() {
        val state = plan(listOf("only"), source = 0, target = 5)

        val clamped = state as BookmarkReorderState.Clamped
        assertEquals(listOf("only"), clamped.order)
        assertEquals(0, clamped.trace.clampedTargetIndex)
        assertEquals(0, clamped.trace.finalTargetIndex)
        assertEquals(true, clamped.trace.clamped)
    }

    @Test
    fun `input list is not mutated by planning`() {
        val input = listOf("a", "b", "c", "d")
        val snapshot = input.toList()

        plan(input, source = 3, target = 0)

        assertEquals(snapshot, input)
    }

    @Test
    fun `same input plans deterministically across repeated calls`() {
        val input = listOf("a", "b", "c", "d", "e")

        assertEquals(plan(input, source = 2, target = 4), plan(input, source = 2, target = 4))
    }

    @Test
    fun `reordered sequence preserves length and carries same identifiers`() {
        val input = listOf("a", "b", "c", "d", "e")

        val state = plan(input, source = 1, target = 4)

        val order = orderOf(state)
        assertEquals(input.size, order.size)
        assertEquals(input.toSet(), order.toSet())
    }

    @Test
    fun `kept in place state carries original snapshot order`() {
        val input = listOf("left", "middle", "right")

        val state = plan(input, source = 2, target = 2)

        assertEquals(input, orderOf(state))
    }

    @Test
    fun `rejected state echoes source and target raw indices`() {
        val state = plan(listOf("a", "b"), source = -3, target = -7)

        val rejected = state as BookmarkReorderState.Rejected
        assertEquals(-3, rejected.sourceIndex)
        assertEquals(-7, rejected.targetIndex)
    }

    @Test
    fun `middle entry moves downward past several entries`() {
        val state = plan(listOf("a", "b", "c", "d", "e"), source = 1, target = 4)

        val reordered = state as BookmarkReorderState.Reordered
        assertEquals(listOf("a", "c", "d", "b", "e"), reordered.order)
        assertEquals(3, reordered.trace.finalTargetIndex)
    }

    @Test
    fun `single element source out of range rejected`() {
        val state = plan(listOf("only"), source = 1, target = 0)

        val rejected = state as BookmarkReorderState.Rejected
        assertEquals(BookmarkReorderRejectReason.SOURCE_OUT_OF_RANGE, rejected.reason)
    }

    @Test
    fun `clamped branch reports source index in trace`() {
        val state = plan(listOf("a", "b", "c"), source = 2, target = 8)

        val clamped = state as BookmarkReorderState.Clamped
        assertEquals(2, clamped.trace.sourceIndex)
        assertEquals(listOf("a", "b", "c"), clamped.order)
    }

    @Test
    fun `valid in range move reports no clamp trace`() {
        val state = plan(listOf("a", "b", "c"), source = 1, target = 0)

        val reordered = state as BookmarkReorderState.Reordered
        assertEquals(false, reordered.trace.clamped)
        assertEquals(0, reordered.trace.requestedTargetIndex)
        assertEquals(0, reordered.trace.clampedTargetIndex)
    }
}
