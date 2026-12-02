package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架批量操作状态机单测：锁定逐项选择 / 全选 / 反选 / 跨组选择、删除二次确认、
 * 确认后执行、部分失败逐条原因、超量拒绝、重复执行幂等、空选择拒收、快照不可变、
 * 移动分组后选择清空。纯 JVM，无 android / androidx / ui 依赖；单测只写不跑，
 * 编译与断言真值留云端 CI / B 段。
 */
class ShelfBatchMachineTest {

    private val available = setOf("a", "b", "c", "d", "e")

    /** 起手未选择态。 */
    private fun idle(): ShelfBatchState = ShelfBatchMachine.initial()

    /** 便捷迁移：默认书目全集为 [available]。 */
    private fun reduce(state: ShelfBatchState, event: ShelfBatchEvent): ShelfBatchState =
        ShelfBatchMachine.reduce(state, event, available)

    /** 取选择中分支；非该分支直接失败，避免断言落空到 null。 */
    private fun asSelecting(state: ShelfBatchState): ShelfBatchState.Selecting = when (state) {
        is ShelfBatchState.Selecting -> state
        else -> error("期望 Selecting，实际：${state::class.simpleName}")
    }

    /** 取待确认分支；非该分支直接失败。 */
    private fun asAwaiting(state: ShelfBatchState): ShelfBatchState.AwaitingConfirm = when (state) {
        is ShelfBatchState.AwaitingConfirm -> state
        else -> error("期望 AwaitingConfirm，实际：${state::class.simpleName}")
    }

    /** 取执行中分支；非该分支直接失败。 */
    private fun asExecuting(state: ShelfBatchState): ShelfBatchState.Executing = when (state) {
        is ShelfBatchState.Executing -> state
        else -> error("期望 Executing，实际：${state::class.simpleName}")
    }

    /** 取全部完成分支；非该分支直接失败。 */
    private fun asCompleted(state: ShelfBatchState): ShelfBatchState.Completed = when (state) {
        is ShelfBatchState.Completed -> state
        else -> error("期望 Completed，实际：${state::class.simpleName}")
    }

    /** 取部分失败分支；非该分支直接失败。 */
    private fun asPartial(state: ShelfBatchState): ShelfBatchState.PartiallyFailed = when (state) {
        is ShelfBatchState.PartiallyFailed -> state
        else -> error("期望 PartiallyFailed，实际：${state::class.simpleName}")
    }

    /** 取显式拒绝分支；非该分支直接失败。 */
    private fun asRejected(state: ShelfBatchState): ShelfBatchState.Rejected = when (state) {
        is ShelfBatchState.Rejected -> state
        else -> error("期望 Rejected，实际：${state::class.simpleName}")
    }

    /** 取超量拒绝分支；非该分支直接失败。 */
    private fun asOverLimit(state: ShelfBatchState): ShelfBatchState.OverLimitRejected = when (state) {
        is ShelfBatchState.OverLimitRejected -> state
        else -> error("期望 OverLimitRejected，实际：${state::class.simpleName}")
    }

    /** 取失败态分支；非该分支直接失败。 */
    private fun asFailed(state: ShelfBatchState): ShelfBatchState.Failed = when (state) {
        is ShelfBatchState.Failed -> state
        else -> error("期望 Failed，实际：${state::class.simpleName}")
    }

    @Test
    fun `逐项勾选一本书进入选择中`() {
        val next = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))

        val selecting = asSelecting(next)
        assertEquals(setOf("a"), selecting.selectedIds)
    }

    @Test
    fun `再次勾选同一本书取消选择回到未选择`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.ToggleSelect("a"))

        assertTrue("取消勾选最后一项后应回到 Idle", state is ShelfBatchState.Idle)
    }

    @Test
    fun `全选候选书目整体进入选择中`() {
        val next = reduce(idle(), ShelfBatchEvent.SelectAll(available))

        val selecting = asSelecting(next)
        assertEquals(available, selecting.selectedIds)
    }

    @Test
    fun `反选补入未选中项并移出已选中项`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.InvertSelection(available))

        val selecting = asSelecting(state)
        assertEquals(setOf("b", "c", "d", "e"), selecting.selectedIds)
    }

    @Test
    fun `跨组选择合法保留分属两组的书目`() {
        val crossAvailable = setOf("春秋-a", "春秋-b", "三国-a", "三国-c")
        var state: ShelfBatchState = ShelfBatchMachine.reduce(
            ShelfBatchMachine.initial(),
            ShelfBatchEvent.ToggleSelect("春秋-a"),
            crossAvailable,
        )
        state = ShelfBatchMachine.reduce(
            state,
            ShelfBatchEvent.ToggleSelect("三国-c"),
            crossAvailable,
        )

        val selecting = asSelecting(state)
        assertEquals(setOf("春秋-a", "三国-c"), selecting.selectedIds)
    }

    @Test
    fun `删除未确认停留在待确认不进入执行`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.DELETE))

        val awaiting = asAwaiting(state)
        assertEquals(ShelfBatchOp.DELETE, awaiting.op)
        assertFalse("未确认不得进入执行中", state is ShelfBatchState.Executing)
    }

    @Test
    fun `确认后删除进入执行并整批完成`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.ToggleSelect("b"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.DELETE))
        state = reduce(state, ShelfBatchEvent.Confirm)
        val executing = asExecuting(state)
        assertEquals(setOf("a", "b"), executing.selectedIds)

        state = reduce(
            state,
            ShelfBatchEvent.SubmitReport(ShelfBatchReport(listOf("a", "b"), emptyList())),
        )

        val completed = asCompleted(state)
        assertEquals(listOf("a", "b"), completed.successes)
    }

    @Test
    fun `部分失败逐条携带原因不吞失败`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.ToggleSelect("b"))
        state = reduce(state, ShelfBatchEvent.ToggleSelect("c"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.MARK_READ))
        state = reduce(state, ShelfBatchEvent.Confirm)
        state = reduce(
            state,
            ShelfBatchEvent.SubmitReport(
                ShelfBatchReport(
                    successes = listOf("a"),
                    failures = listOf(
                        ShelfBatchFailure("b", "书签占用无法置已读"),
                        ShelfBatchFailure("c", "书源缺失进度不可写"),
                    ),
                ),
            ),
        )

        val partial = asPartial(state)
        assertEquals(listOf("a"), partial.successes)
        assertEquals(2, partial.failures.size)
        assertEquals("b", partial.failures[0].id)
        assertEquals("书签占用无法置已读", partial.failures[0].reason)
        assertEquals("c", partial.failures[1].id)
        assertEquals("书源缺失进度不可写", partial.failures[1].reason)
    }

    @Test
    fun `超量拒绝不改动既有选择记忆`() {
        val overAvailable = (1..ShelfBatchMachine.MAX_BATCH_SIZE + 1).map { "b$it" }.toSet()
        val next = ShelfBatchMachine.reduce(
            idle(),
            ShelfBatchEvent.SelectAll(overAvailable),
            overAvailable,
        )

        val rejected = asOverLimit(next)
        assertEquals(ShelfBatchMachine.MAX_BATCH_SIZE + 1, rejected.attemptedCount)
        assertEquals(ShelfBatchMachine.MAX_BATCH_SIZE, rejected.limit)
        assertTrue("超量拒绝前为未选择态", rejected.previous is ShelfBatchState.Idle)
    }

    @Test
    fun `同批次重复回执幂等原样返回`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.DELETE))
        state = reduce(state, ShelfBatchEvent.Confirm)
        state = reduce(
            state,
            ShelfBatchEvent.SubmitReport(ShelfBatchReport(listOf("a"), emptyList())),
        )
        val first = asCompleted(state)

        val repeat = reduce(
            state,
            ShelfBatchEvent.SubmitReport(ShelfBatchReport(listOf("a"), emptyList())),
        )

        assertTrue("重复相同回执应幂等返回同一实例", repeat === first)
    }

    @Test
    fun `空选择发起操作被显式拒收`() {
        val next = reduce(idle(), ShelfBatchEvent.RequestOp(ShelfBatchOp.DELETE))

        val rejected = asRejected(next)
        assertEquals(ShelfBatchRejectReason.EMPTY_SELECTION, rejected.reason)
    }

    @Test
    fun `快照不可变外部改原集合不影响状态内选择`() {
        val mutable = mutableSetOf("a", "b")
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.SelectAll(mutable))
        mutable.add("zzz")
        mutable.clear()

        val selecting = asSelecting(state)
        assertEquals(setOf("a", "b"), selecting.selectedIds)
    }

    @Test
    fun `移动分组完成后选择集清空复位`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.ToggleSelect("b"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.MOVE_TO_GROUP, "散文组"))
        state = reduce(state, ShelfBatchEvent.Confirm)
        state = reduce(
            state,
            ShelfBatchEvent.SubmitReport(ShelfBatchReport(listOf("a", "b"), emptyList())),
        )
        asCompleted(state)

        state = reduce(state, ShelfBatchEvent.Reset)
        assertTrue("完成复位后应为未选择态", state is ShelfBatchState.Idle)
    }

    @Test
    fun `取消待确认保留原选择回到选择中`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.REMOVE_FROM_GROUP))
        state = reduce(state, ShelfBatchEvent.Cancel)

        val selecting = asSelecting(state)
        assertEquals(setOf("a"), selecting.selectedIds)
    }

    @Test
    fun `未知书目 id 勾选被拒收`() {
        val next = reduce(idle(), ShelfBatchEvent.ToggleSelect("未知书"))

        val rejected = asRejected(next)
        assertEquals(ShelfBatchRejectReason.UNKNOWN_BOOK_ID, rejected.reason)
    }

    @Test
    fun `空白书 id 勾选被拒收`() {
        val next = reduce(idle(), ShelfBatchEvent.ToggleSelect("   "))

        val rejected = asRejected(next)
        assertEquals(ShelfBatchRejectReason.BLANK_BOOK_ID, rejected.reason)
    }

    @Test
    fun `移入分组缺目标分组键被拒收`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        val next = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.MOVE_TO_GROUP, null))

        val rejected = asRejected(next)
        assertEquals(ShelfBatchRejectReason.BLANK_TARGET_GROUP, rejected.reason)
    }

    @Test
    fun `反选至空集合回到未选择`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.SelectAll(available))
        state = reduce(state, ShelfBatchEvent.InvertSelection(available))

        assertTrue("反选清空后应回到 Idle", state is ShelfBatchState.Idle)
    }

    @Test
    fun `回执覆盖不全落失败态不静默裁剪`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.ToggleSelect("b"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.DELETE))
        state = reduce(state, ShelfBatchEvent.Confirm)
        val next = reduce(
            state,
            ShelfBatchEvent.SubmitReport(ShelfBatchReport(listOf("a"), emptyList())),
        )

        val failed = asFailed(next)
        assertEquals(ShelfBatchFailureReason.STATE_CORRUPT, failed.reason)
        assertTrue(failed.message.contains("回执覆盖不全"))
    }

    @Test
    fun `锁定态上再改选择被拒收`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.DELETE))
        state = reduce(state, ShelfBatchEvent.Confirm)
        asExecuting(state)

        val next = reduce(state, ShelfBatchEvent.ToggleSelect("b"))
        val rejected = asRejected(next)
        assertEquals(ShelfBatchRejectReason.SELECTION_LOCKED, rejected.reason)
    }

    @Test
    fun `非待确认态收到确认被拒收`() {
        val next = reduce(idle(), ShelfBatchEvent.Confirm)

        val rejected = asRejected(next)
        assertEquals(ShelfBatchRejectReason.CONFIRM_NOT_PENDING, rejected.reason)
    }

    @Test
    fun `部分失败批次不一致重复回执落已结算失败`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.ToggleSelect("b"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.DELETE))
        state = reduce(state, ShelfBatchEvent.Confirm)
        state = reduce(
            state,
            ShelfBatchEvent.SubmitReport(
                ShelfBatchReport(
                    successes = listOf("a"),
                    failures = listOf(ShelfBatchFailure("b", "删除冲突")),
                ),
            ),
        )
        asPartial(state)

        val next = reduce(
            state,
            ShelfBatchEvent.SubmitReport(
                ShelfBatchReport(successes = listOf("a", "b"), failures = emptyList()),
            ),
        )
        val failed = asFailed(next)
        assertEquals(ShelfBatchFailureReason.BATCH_ALREADY_SETTLED, failed.reason)
    }

    @Test
    fun `标记已读整批无失败落全部完成`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.ToggleSelect("c"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.MARK_READ))
        state = reduce(state, ShelfBatchEvent.Confirm)
        state = reduce(
            state,
            ShelfBatchEvent.SubmitReport(ShelfBatchReport(listOf("a", "c"), emptyList())),
        )

        val completed = asCompleted(state)
        assertEquals(listOf("a", "c"), completed.successes)
    }

    @Test
    fun `任意失败态收到复位回到未选择`() {
        var state: ShelfBatchState = reduce(idle(), ShelfBatchEvent.ToggleSelect("a"))
        state = reduce(state, ShelfBatchEvent.RequestOp(ShelfBatchOp.DELETE))
        state = reduce(state, ShelfBatchEvent.Confirm)
        state = reduce(
            state,
            ShelfBatchEvent.SubmitReport(ShelfBatchReport(listOf("a"), emptyList())),
        )
        state = reduce(
            state,
            ShelfBatchEvent.SubmitReport(ShelfBatchReport(listOf("a", "b"), emptyList())),
        )
        asFailed(state)

        state = reduce(state, ShelfBatchEvent.Reset)
        assertTrue("复位后应回到 Idle", state is ShelfBatchState.Idle)
    }
}
