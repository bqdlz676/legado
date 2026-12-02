package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkUndoStack] 墨迹操作撤销 / 重做双栈状态机单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：落笔入栈、撤销、重做、撤销后新操作清重做、空栈撤销拒绝、空重做栈拒绝、栈深裁剪丢最旧、
 * 清空单体可撤销、批量操作单次撤销、连续撤销重做到原态、幂等、擦除操作、撤销 / 重做深度分支互斥、
 * 栈满后仍可撤销、非法记录拒绝且栈不变、事件分派通路。每条用例标注「改坏哪条生产规则会让它红」；
 * 断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class InkUndoStackTest {

    /** 构造默认栈（栈深兜底 50）；需要裁剪口径时按 [maxDepth] 收窄。 */
    private fun stack(maxDepth: Int = InkUndoConfig.DEFAULT_MAX_DEPTH): InkUndoStack =
        InkUndoStack(InkUndoConfig(maxDepth = maxDepth))

    /** 取可撤销态；非 [InkUndoState.Undoable] 时断言失败，避免空宽继续往下断。 */
    private fun requireUndoable(state: InkUndoState): InkUndoState.Undoable {
        assertTrue("应为 Undoable 可撤销态，实得 $state", state is InkUndoState.Undoable)
        return state as InkUndoState.Undoable
    }

    /** 取可重做态；非 [InkUndoState.Redoable] 时断言失败。 */
    private fun requireRedoable(state: InkUndoState): InkUndoState.Redoable {
        assertTrue("应为 Redoable 可重做态，实得 $state", state is InkUndoState.Redoable)
        return state as InkUndoState.Redoable
    }

    /** 取栈满丢弃态；非 [InkUndoState.DroppedOldest] 时断言失败。 */
    private fun requireDropped(state: InkUndoState): InkUndoState.DroppedOldest {
        assertTrue("应为 DroppedOldest 丢弃态，实得 $state", state is InkUndoState.DroppedOldest)
        return state as InkUndoState.DroppedOldest
    }

    /** 取拒绝态；非 [InkUndoState.Rejected] 时断言失败。 */
    private fun requireRejected(state: InkUndoState): InkUndoState.Rejected {
        assertTrue("应为 Rejected 拒绝态，实得 $state", state is InkUndoState.Rejected)
        return state as InkUndoState.Rejected
    }

    // ① 落笔入栈：新记录压撤销栈，重做深度为 0，栈顶即本条。
    @Test
    fun record_stroke_pushedToUndo_andRedoDepthZero() {
        val s = stack()
        val state = s.record(InkOperation.stroke(listOf("s1")))

        val undoable = requireUndoable(state)
        assertEquals("撤销深度应为 1", 1, undoable.undoDepth)
        assertEquals("刚记录时重做深度应为 0", 0, undoable.redoDepth)
        assertEquals("栈顶应为刚记录的笔迹", "s1", undoable.last.strokeIds.single())
        assertEquals("内部撤销栈深度与结论一致", 1, s.undoDepth)
        assertEquals("内部重做栈应为空", 0, s.redoDepth)
    }

    // ② 撤销：撤销栈顶搬到重做栈，两侧深度各退进一步。
    @Test
    fun undo_movesTopToRedo() {
        val s = stack()
        s.record(InkOperation.stroke(listOf("s1")))
        s.record(InkOperation.stroke(listOf("s2")))

        val state = s.undo()

        val undoable = requireUndoable(state)
        assertEquals("撤销一步后撤销深度应为 1", 1, undoable.undoDepth)
        assertEquals("撤销一步后重做深度应为 1", 1, undoable.redoDepth)
        assertEquals("重做栈顶应为刚搬出的 s2", "s2", s.redoRecords().last().strokeIds.single())
    }

    // ③ 重做：重做栈顶搬回撤销栈，记录次序复原。
    @Test
    fun redo_movesTopBackToUndo() {
        val s = stack()
        s.record(InkOperation.stroke(listOf("s1")))
        s.record(InkOperation.stroke(listOf("s2")))
        s.undo()

        val state = s.redo()

        val undoable = requireUndoable(state)
        assertEquals("重做后撤销深度应为 2", 2, undoable.undoDepth)
        assertEquals("重做后重做深度应为 0", 0, undoable.redoDepth)
        assertEquals("撤销栈顶应为 s2", "s2", undoable.last.strokeIds.single())
    }

    // ④ 撤销后新操作必须清空重做栈：标准双栈约定，旧重做链不再可达。
    @Test
    fun newRecord_afterUndo_clearsRedo() {
        val s = stack()
        s.record(InkOperation.stroke(listOf("s1")))
        s.record(InkOperation.stroke(listOf("s2")))
        s.undo()
        assertEquals("撤销后重做深度应为 1", 1, s.redoDepth)

        val state = s.record(InkOperation.stroke(listOf("s3")))

        val undoable = requireUndoable(state)
        assertEquals("新记录后撤销深度应为 2", 2, undoable.undoDepth)
        assertEquals("新记录必须清空重做栈", 0, undoable.redoDepth)
        assertEquals("内部重做栈应为空", 0, s.redoDepth)
    }

    // ⑤ 空栈撤销拒绝：落 NO_UNDO，两栈原样不动。
    @Test
    fun undo_onEmpty_rejected_noUndo() {
        val s = stack()

        val state = s.undo()

        val rejected = requireRejected(state)
        assertEquals("原因应为无可撤销", InkUndoRejectReason.NO_UNDO, rejected.reason)
        assertEquals("拒绝后撤销栈仍为空", 0, s.undoDepth)
        assertEquals("拒绝后重做栈仍为空", 0, s.redoDepth)
    }

    // ⑥ 重做栈为空时重做拒绝：落 NO_REDO，栈不变。
    @Test
    fun redo_onEmpty_rejected_noRedo() {
        val s = stack()
        s.record(InkOperation.stroke(listOf("s1")))

        val state = s.redo()

        val rejected = requireRejected(state)
        assertEquals("原因应为无可重做", InkUndoRejectReason.NO_REDO, rejected.reason)
        assertEquals("拒绝后撤销深度仍为 1", 1, s.undoDepth)
        assertEquals("拒绝后重做栈仍为空", 0, s.redoDepth)
    }

    // ⑦ 栈深裁剪：超上限丢最旧，显式标 dropped，新记录仍入栈且栈顶正确。
    @Test
    fun record_beyondCapacity_dropsOldest_marksDropped() {
        val s = stack(maxDepth = 3)
        s.record(InkOperation.stroke(listOf("s1")))
        s.record(InkOperation.stroke(listOf("s2")))
        s.record(InkOperation.stroke(listOf("s3")))
        s.record(InkOperation.stroke(listOf("s4")))

        val fifth = s.record(InkOperation.stroke(listOf("s5")))

        val dropped = requireDropped(fifth)
        assertEquals("裁剪后撤销深度等于上限 3", 3, dropped.undoDepth)
        assertEquals("本次丢弃最旧 1 条", 1, dropped.dropped)
        assertEquals("栈顶应为最新 s5", "s5", dropped.last.strokeIds.single())
        val remaining = s.undoRecords().map { it.strokeIds.single() }
        assertEquals("最旧两条 s1/s2 已被挤出", listOf("s3", "s4", "s5"), remaining)
    }

    // ⑧ 清空操作作为单体可撤销：一步撤销整板清空，不拆成逐笔。
    @Test
    fun clear_operation_isSingleUndoableUnit() {
        val s = stack()
        s.record(InkOperation.stroke(listOf("s1", "s2")))

        val state = s.record(InkOperation.clear(listOf("s1", "s2")))

        val undoable = requireUndoable(state)
        assertTrue("栈顶应为清空记录", undoable.last.isClear)
        assertEquals("清空记录携带被清 id", listOf("s1", "s2"), undoable.last.strokeIds)

        val undone = s.undo()
        val afterUndo = requireUndoable(undone)
        assertEquals("撤销清空后撤销深度回到 1", 1, afterUndo.undoDepth)
        assertEquals("清空记录已搬到重做栈", 1, s.redoDepth)
    }

    // ⑨ 批量落笔合并为一条记录：一次撤销整批回退，不逐笔成栈。
    @Test
    fun batchStroke_singleUndoRevertsWholeBatch() {
        val s = stack()
        val state = s.record(InkOperation.stroke(listOf("b1", "b2", "b3")))

        val undoable = requireUndoable(state)
        assertEquals("一批多笔迹只占一条记录", 1, undoable.undoDepth)

        s.undo()
        assertEquals("一次撤销后重做栈只有一条批量记录", 1, s.redoDepth)
        assertEquals("批量记录三笔 id 完整保留", listOf("b1", "b2", "b3"), s.redoRecords().single().strokeIds)
    }

    // ⑩ 连续撤销到底再连续重做回来：深度与栈顶次序回到原态。
    @Test
    fun undoAll_thenRedoAll_restoresOriginal() {
        val s = stack()
        listOf("a", "b", "c").forEach { s.record(InkOperation.stroke(listOf(it))) }

        repeat(3) { s.undo() }
        assertEquals("撤销到底后撤销栈为空", 0, s.undoDepth)
        assertEquals("撤销到底后重做深度为 3", 3, s.redoDepth)

        repeat(3) { s.redo() }
        assertEquals("重做回来后撤销深度为 3", 3, s.undoDepth)
        assertEquals("重做回来后重做栈为空", 0, s.redoDepth)
        val last = s.undoRecords().last()
        assertEquals("栈顶次序复原为 c", "c", last.strokeIds.single())
    }

    // ⑪ 幂等：空栈连续撤销 / 重做，拒绝重复出现且深度计数一致，不随调用次数漂移。
    @Test
    fun repeatedUndo_onEmpty_idempotent_depthStable() {
        val s = stack()

        repeat(3) {
            val rejected = requireRejected(s.undo())
            assertEquals(InkUndoRejectReason.NO_UNDO, rejected.reason)
        }
        repeat(3) {
            val rejected = requireRejected(s.redo())
            assertEquals(InkUndoRejectReason.NO_REDO, rejected.reason)
        }
        assertEquals("连续拒绝后撤销深度仍为 0", 0, s.undoDepth)
        assertEquals("连续拒绝后重做深度仍为 0", 0, s.redoDepth)
    }

    // ⑫ 擦除记录入栈可撤销：被擦 id 列表随记录留痕。
    @Test
    fun erase_recordedAndUndoable() {
        val s = stack()
        val state = s.record(InkOperation.erase(listOf("e1", "e2")))

        val undoable = requireUndoable(state)
        assertEquals("擦除记录类型为 ERASE", InkOpType.ERASE, undoable.last.type)
        assertEquals("擦除记录携带被擦 id", listOf("e1", "e2"), undoable.last.strokeIds)

        s.undo()
        assertEquals("擦除记录可搬到重做栈", 1, s.redoDepth)
    }

    // ⑬ 深度分支互斥：纯可撤销态重做深度为 0；纯可重做态撤销深度为 0；拒绝不改两侧深度。
    @Test
    fun undoAndRedoDepths_mutuallyExclusivePerBranch() {
        val s = stack()
        s.record(InkOperation.stroke(listOf("x")))

        val fresh = requireUndoable(s.state())
        assertEquals("纯可撤销态重做深度为 0", 0, fresh.redoDepth)

        val emptied = requireRedoable(s.undo())
        assertEquals("纯可重做态撤销深度为 0", 0, emptied.undoDepth)

        val rejected = requireRejected(s.undo())
        assertEquals("无可撤销原因", InkUndoRejectReason.NO_UNDO, rejected.reason)
        assertEquals("拒绝后重做深度仍为 1", 1, s.redoDepth)
    }

    // ⑭ 栈满裁剪后仍可正常撤销：丢弃最旧不锁死后续流转。
    @Test
    fun afterCapacityFull_stillUndoable() {
        val s = stack(maxDepth = 2)
        s.record(InkOperation.stroke(listOf("a")))
        s.record(InkOperation.stroke(listOf("b")))
        s.record(InkOperation.stroke(listOf("c")))

        val firstUndo = requireUndoable(s.undo())
        assertEquals("栈满后撤销深度为 1", 1, firstUndo.undoDepth)
        assertEquals("栈满后重做深度为 1", 1, firstUndo.redoDepth)

        val secondUndo = requireRedoable(s.undo())
        assertEquals("再次撤销后撤销栈为空", 0, secondUndo.undoDepth)
        assertEquals("再次撤销后重做深度为 2", 2, secondUndo.redoDepth)
    }

    // ⑮ 非法记录拒绝：落笔 id 列表为空，落 ILLEGAL_OPERATION 且栈不变。
    @Test
    fun illegalOperation_emptyStrokeIds_rejected_stackUnchanged() {
        val s = stack()
        s.record(InkOperation.stroke(listOf("keep")))

        val state = s.record(InkOperation.stroke(emptyList()))

        val rejected = requireRejected(state)
        assertEquals("原因应为操作非法", InkUndoRejectReason.ILLEGAL_OPERATION, rejected.reason)
        assertEquals("非法记录未入栈，撤销深度仍为 1", 1, s.undoDepth)
    }

    // ⑯ 非法记录拒绝：重复 id 不被接受。
    @Test
    fun illegalOperation_duplicateIds_rejected() {
        val s = stack()

        val state = s.record(InkOperation.erase(listOf("dup", "dup")))

        val rejected = requireRejected(state)
        assertEquals(InkUndoRejectReason.ILLEGAL_OPERATION, rejected.reason)
        assertEquals("重复 id 记录未入栈", 0, s.undoDepth)
    }

    // ⑰ 非法记录拒绝：空白串 id 不被接受。
    @Test
    fun illegalOperation_blankId_rejected() {
        val s = stack()

        val state = s.record(InkOperation.stroke(listOf("ok", "  ")))

        val rejected = requireRejected(state)
        assertEquals(InkUndoRejectReason.ILLEGAL_OPERATION, rejected.reason)
        assertEquals("空白 id 记录未入栈", 0, s.undoDepth)
    }

    // ⑱ 事件分派通路：Undo / Redo / Record 事件与直调方法结论一致。
    @Test
    fun dispatchEvent_matchesDirectCall() {
        val s = stack()
        s.dispatch(InkUndoEvent.Record(InkOperation.stroke(listOf("evt1"))))
        s.dispatch(InkUndoEvent.Record(InkOperation.stroke(listOf("evt2"))))

        val undone = requireUndoable(s.dispatch(InkUndoEvent.Undo))
        assertEquals("事件撤销后撤销深度为 1", 1, undone.undoDepth)
        assertEquals("事件撤销后重做深度为 1", 1, undone.redoDepth)

        val redone = requireUndoable(s.dispatch(InkUndoEvent.Redo))
        assertEquals("事件重做后撤销深度为 2", 2, redone.undoDepth)
    }

    // ⑲ 清空允许空 id 列表：整板清空无逐笔 id 可记时仍为合法单体记录。
    @Test
    fun clear_withoutIds_isLegalSingleRecord() {
        val s = stack()

        val state = s.record(InkOperation.clear())

        val undoable = requireUndoable(state)
        assertTrue("无 id 清空记录合法入栈", undoable.last.isClear)
        assertEquals("空 id 列表原样留痕", emptyList<String>(), undoable.last.strokeIds)
    }
}
