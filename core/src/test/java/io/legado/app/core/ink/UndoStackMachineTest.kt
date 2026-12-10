package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [UndoStackMachine] 撤销重做栈纯函数状态机单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：首入栈、窗口内合并、超窗口新栈、合并后栈深不变、入栈清重做、撤销一次、撤销到空拒绝、
 * 重做一次、重做到底拒绝、超容量裁最旧、容量零拒绝、标识空拒绝、窗口非法拒绝、幂等、两组操作交错、
 * 大样本抽样；另补清空允许空标识、事件分派通路、时间倒退不合并、异标识不合并、合并后可撤销、序号
 * 单调。每条用例标注「改坏哪条生产规则会让它红」；断言均为可失败断言，禁 `assertTrue(true)` 空转。
 */
class UndoStackMachineTest {

    /** 构造初始机器结果；需要裁剪 / 窗口口径时按 [capacity] / [windowMs] 收窄。 */
    private fun boot(
        capacity: Int = UndoStackConfig.DEFAULT_CAPACITY,
        windowMs: Long = UndoStackConfig.DEFAULT_MERGE_WINDOW_MS,
    ): UndoStackMachine.Result =
        UndoStackMachine.initial(UndoStackConfig(capacity = capacity, mergeWindowMs = windowMs))

    /** 取已入栈态；非 [UndoStackState.Pushed] 时断言失败，避免空宽继续往下断。 */
    private fun requirePushed(state: UndoStackState): UndoStackState.Pushed {
        assertTrue("应为 Pushed 已入栈态，实得 $state", state is UndoStackState.Pushed)
        return state as UndoStackState.Pushed
    }

    /** 取已合并态；非 [UndoStackState.Merged] 时断言失败。 */
    private fun requireMerged(state: UndoStackState): UndoStackState.Merged {
        assertTrue("应为 Merged 已合并态，实得 $state", state is UndoStackState.Merged)
        return state as UndoStackState.Merged
    }

    /** 取已撤销态；非 [UndoStackState.Undone] 时断言失败。 */
    private fun requireUndone(state: UndoStackState): UndoStackState.Undone {
        assertTrue("应为 Undone 已撤销态，实得 $state", state is UndoStackState.Undone)
        return state as UndoStackState.Undone
    }

    /** 取已重做态；非 [UndoStackState.Redone] 时断言失败。 */
    private fun requireRedone(state: UndoStackState): UndoStackState.Redone {
        assertTrue("应为 Redone 已重做态，实得 $state", state is UndoStackState.Redone)
        return state as UndoStackState.Redone
    }

    /** 取拒绝态；非 [UndoStackState.Rejected] 时断言失败。 */
    private fun requireRejected(state: UndoStackState): UndoStackState.Rejected {
        assertTrue("应为 Rejected 拒绝态，实得 $state", state is UndoStackState.Rejected)
        return state as UndoStackState.Rejected
    }

    // ① 首入栈：新条目压撤销栈，游标与总深度为 1，条目字段原样留痕。
    @Test
    fun firstPush_pushed_cursorAndDepthOne() {
        var r = boot()

        r = UndoStackMachine.push(r.model, strokeId = "s1", timestampMs = 1_000L, type = UndoOpType.STROKE)

        val pushed = requirePushed(r.state)
        assertEquals("游标应为撤销深度 1", 1, r.model.cursor)
        assertEquals("总深度应为 1", 1, r.model.depth)
        assertEquals("栈顶标识应为 s1", "s1", pushed.entry.strokeId)
        assertEquals("栈顶时间戳应原样留痕", 1_000L, pushed.entry.timestampMs)
        assertEquals("重做栈应为空", 0, r.model.redo.size)
    }

    // ② 合并窗口内合并：同标识同类型、差值 200ms ≤ 500ms，并入栈顶，沿用原序号。
    @Test
    fun push_sameStrokeWithinWindow_merged() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)

        r = UndoStackMachine.push(r.model, "s1", 1_200L, UndoOpType.STROKE)

        val merged = requireMerged(r.state)
        assertEquals("合并沿用被并入条目的序号", 1L, merged.mergedSeq)
        assertEquals("合并后时间戳更新为最新一次", 1_200L, merged.entry.timestampMs)
        assertEquals("合并后栈内只有一条", 1, r.model.undo.size)
    }

    // ③ 超窗口新栈：同标识但差值 600ms > 500ms 窗口，另起一条入栈。
    @Test
    fun push_sameStrokeBeyondWindow_newStackEntry() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)

        r = UndoStackMachine.push(r.model, "s1", 1_600L, UndoOpType.STROKE)

        requirePushed(r.state)
        assertEquals("超窗口应新入栈，撤销深度为 2", 2, r.model.undo.size)
        assertEquals("两条时间戳分别留痕", listOf(1_000L, 1_600L), r.model.undo.map { it.timestampMs })
    }

    // ④ 合并后栈深不变：窗口内连续两次微批，总深度始终为 1，不新增栈深。
    @Test
    fun merge_doesNotIncreaseDepth() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)
        val depthBeforeMerge = r.model.depth

        r = UndoStackMachine.push(r.model, "s1", 1_100L, UndoOpType.STROKE)
        r = UndoStackMachine.push(r.model, "s1", 1_200L, UndoOpType.STROKE)

        assertEquals("合并前后总深度不变", depthBeforeMerge, r.model.depth)
        assertEquals("连续合并后栈内仍只有一条", 1, r.model.undo.size)
    }

    // ⑤ 入栈清空重做栈：撤销产生的重做链，被新入栈立即清空，旧重做不再可达。
    @Test
    fun push_afterUndo_clearsRedo() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)
        r = UndoStackMachine.push(r.model, "s2", 1_100L, UndoOpType.STROKE)
        r = UndoStackMachine.undo(r.model)
        assertEquals("撤销后重做深度应为 1", 1, r.model.redo.size)

        r = UndoStackMachine.push(r.model, "s3", 1_200L, UndoOpType.STROKE)

        requirePushed(r.state)
        assertEquals("新入栈必须清空重做栈", 0, r.model.redo.size)
        assertEquals("撤销深度为 2（s1 + s3）", 2, r.model.undo.size)
    }

    // ⑥ 撤销一次：撤销栈顶搬到重做栈，游标退一步，搬出条目随结论回显。
    @Test
    fun undo_oneStep_movesTopToRedo() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)
        r = UndoStackMachine.push(r.model, "s2", 1_100L, UndoOpType.STROKE)

        r = UndoStackMachine.undo(r.model)

        val undone = requireUndone(r.state)
        assertEquals("撤销一步后撤销深度为 1", 1, r.model.undo.size)
        assertEquals("撤销一步后重做深度为 1", 1, r.model.redo.size)
        assertEquals("搬出的应为栈顶 s2", "s2", undone.movedToRedo.strokeId)
    }

    // ⑦ 撤销到空再撤销：落 NO_UNDO 拒绝，模型原样不动，深度不漂移。
    @Test
    fun undo_onEmpty_rejected_noUndo_modelUnchanged() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)
        r = UndoStackMachine.undo(r.model)
        assertEquals("撤销到底后撤销栈为空", 0, r.model.undo.size)

        r = UndoStackMachine.undo(r.model)

        val rejected = requireRejected(r.state)
        assertEquals("原因应为无可用撤销", UndoRejectReason.NO_UNDO, rejected.reason)
        assertEquals("拒绝后撤销栈仍为空", 0, r.model.undo.size)
        assertEquals("拒绝后重做深度仍为 1", 1, r.model.redo.size)
    }

    // ⑧ 重做一次：重做栈顶搬回撤销栈，游标进一步，次序复原。
    @Test
    fun redo_oneStep_movesTopBackToUndo() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)
        r = UndoStackMachine.push(r.model, "s2", 1_100L, UndoOpType.STROKE)
        r = UndoStackMachine.undo(r.model)

        r = UndoStackMachine.redo(r.model)

        val redone = requireRedone(r.state)
        assertEquals("重做后撤销深度为 2", 2, r.model.undo.size)
        assertEquals("重做后重做栈为空", 0, r.model.redo.size)
        assertEquals("搬回的应为 s2", "s2", redone.movedToUndo.strokeId)
    }

    // ⑨ 重做到底拒绝：未撤销过时重做栈为空，落 NO_REDO 拒绝，模型不变。
    @Test
    fun redo_onEmpty_rejected_noRedo() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)

        r = UndoStackMachine.redo(r.model)

        val rejected = requireRejected(r.state)
        assertEquals("原因应为无可用重做", UndoRejectReason.NO_REDO, rejected.reason)
        assertEquals("拒绝后撤销深度仍为 1", 1, r.model.undo.size)
        assertEquals("拒绝后重做栈仍为空", 0, r.model.redo.size)
    }

    // ⑩ 超容量裁剪：上限 3，连入 5 条，最旧两条被挤出，栈顶次序保持。
    @Test
    fun push_beyondCapacity_dropsOldest() {
        var r = boot(capacity = 3)
        listOf("s1", "s2", "s3", "s4", "s5").forEachIndexed { i, id ->
            r = UndoStackMachine.push(r.model, id, 1_000L + i * 100, UndoOpType.STROKE)
        }

        requirePushed(r.state)
        assertEquals("裁剪后撤销深度等于上限 3", 3, r.model.undo.size)
        assertEquals("总深度等于上限 3", 3, r.model.depth)
        assertEquals("最旧 s1/s2 已被挤出", listOf("s3", "s4", "s5"), r.model.undo.map { it.strokeId })
    }

    // ⑪ 容量零拒绝：配置上限 0，入栈落 CAPACITY_ZERO，模型原样不动。
    @Test
    fun push_capacityZero_rejected() {
        var r = boot(capacity = 0)

        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)

        val rejected = requireRejected(r.state)
        assertEquals("原因应为容量为零", UndoRejectReason.CAPACITY_ZERO, rejected.reason)
        assertEquals("拒绝后模型仍为空", 0, r.model.depth)
    }

    // ⑫ 笔画标识空拒绝：落笔标识为空白串，落 EMPTY_ID，未入栈。
    @Test
    fun push_blankId_rejected_emptyId() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "keep", 1_000L, UndoOpType.STROKE)

        r = UndoStackMachine.push(r.model, "  ", 1_100L, UndoOpType.STROKE)

        val rejected = requireRejected(r.state)
        assertEquals("原因应为操作标识空", UndoRejectReason.EMPTY_ID, rejected.reason)
        assertEquals("非法条目未入栈，撤销深度仍为 1", 1, r.model.undo.size)
    }

    // ⑬ 合并窗口非法拒绝：窗口毫秒为负值，落 INVALID_WINDOW，模型原样不动。
    @Test
    fun push_invalidWindow_rejected() {
        var r = boot(windowMs = -1L)

        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)

        val rejected = requireRejected(r.state)
        assertEquals("原因应为合并窗口非法", UndoRejectReason.INVALID_WINDOW, rejected.reason)
        assertEquals("拒绝后模型仍为空", 0, r.model.depth)
    }

    // ⑭ 幂等：空栈连续撤销 / 重做重复拒绝，深度与序号不随调用次数漂移；同输入两次结论一致。
    @Test
    fun repeatedRejections_idempotent_depthAndSeqStable() {
        var r = boot()
        repeat(3) { r = UndoStackMachine.undo(r.model) }
        repeat(3) { r = UndoStackMachine.redo(r.model) }

        assertEquals("连续拒绝后撤销深度仍为 0", 0, r.model.undo.size)
        assertEquals("连续拒绝后重做深度仍为 0", 0, r.model.redo.size)
        assertEquals("拒绝不消耗序号", 1L, r.model.nextSeq)

        val first = UndoStackMachine.push(boot().model, "x", 1_000L, UndoOpType.STROKE)
        val second = UndoStackMachine.push(boot().model, "x", 1_000L, UndoOpType.STROKE)
        assertEquals("同输入两次深度一致", first.model.depth, second.model.depth)
        assertEquals("同输入两次条目序号一致", first.state, second.state)
    }

    // ⑮ 两组操作交错：A、B、A 交替，异标识不合并；随后同标识回顶且在窗口内才并入。
    @Test
    fun twoStrokeGroups_interleaved_mergeOnlyOnTopSameStroke() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "A", 1_000L, UndoOpType.STROKE)
        r = UndoStackMachine.push(r.model, "B", 1_050L, UndoOpType.STROKE)
        r = UndoStackMachine.push(r.model, "A", 1_100L, UndoOpType.STROKE)

        assertEquals("异标识交错应三条分立", 3, r.model.undo.size)

        r = UndoStackMachine.push(r.model, "A", 1_150L, UndoOpType.STROKE)

        requireMerged(r.state)
        assertEquals("回顶同标识窗口内并入，深度仍为 3", 3, r.model.undo.size)
        assertEquals("栈顶为合并后的 A", "A", r.model.undo.last().strokeId)
    }

    // ⑯ 大样本抽样：60 次交替入栈后栈深与游标到位；撤销 20 步、重做 20 步后回到原态。
    @Test
    fun largeSample_60Ops_depthAndCursorAsserted() {
        var r = boot()
        repeat(60) { i ->
            val id = if (i % 2 == 0) "a" else "b"
            r = UndoStackMachine.push(r.model, id, 1_000L + i * 50L, UndoOpType.STROKE)
        }

        assertEquals("60 次入栈后总深度为 60", 60, r.model.depth)
        assertEquals("60 次入栈后游标为 60", 60, r.model.cursor)
        assertEquals("序号从 1 单调到 60", (1L..60L).toList(), r.model.undo.map { it.seq })

        repeat(20) { r = UndoStackMachine.undo(r.model) }
        assertEquals("撤销 20 步后游标为 40", 40, r.model.cursor)
        assertEquals("撤销 20 步后重做深度为 20", 20, r.model.redo.size)

        repeat(20) { r = UndoStackMachine.redo(r.model) }
        assertEquals("重做 20 步后总深度回到 60", 60, r.model.depth)
        assertEquals("重做 20 步后重做栈为空", 0, r.model.redo.size)
    }

    // ⑰ 清空允许空标识：整板清空无逐笔标识时仍为合法单体记录。
    @Test
    fun clear_withoutId_isLegalSingleEntry() {
        var r = boot()

        r = UndoStackMachine.push(r.model, "", 1_000L, UndoOpType.CLEAR)

        requirePushed(r.state)
        assertEquals("清空条目类型为 CLEAR", UndoOpType.CLEAR, r.model.undo.last().type)
        assertEquals("清空条目标识原样留痕", "", r.model.undo.last().strokeId)
    }

    // ⑱ 事件分派通路：reduce 的 Push / Undo / Redo 事件与直调入口结论一致。
    @Test
    fun reduceEvent_matchesDirectCall() {
        var r = boot()
        r = UndoStackMachine.reduce(r.model, UndoStackEvent.Push("e1", 1_000L, UndoOpType.STROKE))
        r = UndoStackMachine.reduce(r.model, UndoStackEvent.Push("e2", 1_100L, UndoOpType.STROKE))

        val undone = requireUndone(UndoStackMachine.reduce(r.model, UndoStackEvent.Undo).state)
        assertEquals("事件撤销后撤销深度为 1", 1, undone.model.undo.size)
        assertEquals("事件撤销后重做深度为 1", 1, undone.model.redo.size)

        val redone = requireRedone(UndoStackMachine.reduce(undone.model, UndoStackEvent.Redo).state)
        assertEquals("事件重做后撤销深度为 2", 2, redone.model.undo.size)
    }

    // ⑲ 时间倒退不合并：同标识同类型但新条目时间早于栈顶，另起新栈。
    @Test
    fun push_timestampRewound_notMerged() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_200L, UndoOpType.STROKE)

        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)

        requirePushed(r.state)
        assertEquals("时间倒退不合并，撤销深度为 2", 2, r.model.undo.size)
    }

    // ⑳ 异类型不合并：同标识但落笔与擦除分属不同类型，不并入栈顶。
    @Test
    fun push_sameIdDifferentType_notMerged() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)

        r = UndoStackMachine.push(r.model, "s1", 1_100L, UndoOpType.ERASE)

        requirePushed(r.state)
        assertEquals("异类型不合并，撤销深度为 2", 2, r.model.undo.size)
    }

    // ㉑ 合并后可撤销：并入栈顶的微批作为一条单体撤销，一次撤销整批回退。
    @Test
    fun mergedEntry_isSingleUndoableUnit() {
        var r = boot()
        r = UndoStackMachine.push(r.model, "s1", 1_000L, UndoOpType.STROKE)
        r = UndoStackMachine.push(r.model, "s1", 1_100L, UndoOpType.STROKE)
        assertEquals("合并后栈内一条", 1, r.model.undo.size)

        r = UndoStackMachine.undo(r.model)

        requireUndone(r.state)
        assertEquals("一次撤销后撤销栈为空", 0, r.model.undo.size)
        assertEquals("合并条目整批搬到重做栈，重做深度为 1", 1, r.model.redo.size)
    }
}
