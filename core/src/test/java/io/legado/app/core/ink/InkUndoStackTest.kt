package io.legado.app.core.ink

import io.legado.app.core.ink.InkOperation
import io.legado.app.core.ink.InkOpType
import io.legado.app.core.ink.InkUndoConfig
import io.legado.app.core.ink.InkUndoRejectReason
import io.legado.app.core.ink.InkUndoState
import io.legado.app.core.ink.InkUndoStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkUndoStack] 撤销 / 重做双栈纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径（`InkUndoStack.kt` / `InkUndoState.kt`）：
 * 新操作压撤销栈并清空重做栈；超栈深丢最旧记录并显式标 `dropped`，裁剪后栈深等于栈深上限；
 * 撤销把栈顶移到重做栈，重做把重做栈顶移回撤销栈；空栈撤销 / 重做落对应拒绝态且栈不变；
 * 落笔 / 擦除记录须非空、无空白串、无重复，清空允许空列表。栈深阈值只引用源码常量
 * [InkUndoConfig.DEFAULT_MAX_DEPTH]，不自拟步数。
 */
class InkUndoStackTest {

    private fun stroke(id: String) = InkOperation.stroke(listOf(id))

    /** 取可撤销态快照；非 [InkUndoState.Undoable] 时断言失败。 */
    private fun requireUndoable(state: InkUndoState): InkUndoState.Undoable {
        assertTrue("应为 Undoable 可撤销态，实际 $state", state is InkUndoState.Undoable)
        return state as InkUndoState.Undoable
    }

    @Test
    fun `记录一笔入栈 重做深度为零`() {
        val stack = InkUndoStack()
        val state = stack.record(stroke("a"))

        val undoable = requireUndoable(state)
        assertEquals(1, undoable.undoDepth)
        assertEquals(0, undoable.redoDepth)
        assertEquals(InkOpType.STROKE, undoable.last.type)
        assertEquals(listOf("a"), undoable.last.strokeIds)
        assertEquals(1, stack.undoDepth)
        assertEquals(0, stack.redoDepth)
    }

    @Test
    fun `超栈深丢最旧一条 重做栈清空 栈深等于上限`() {
        val stack = InkUndoStack(InkUndoConfig(maxDepth = 3))
        stack.record(stroke("1"))
        stack.record(stroke("2"))
        stack.record(stroke("3"))
        val state = stack.record(stroke("4"))

        assertTrue("应为 DroppedOldest 丢最旧态，实际 $state",
            state is InkUndoState.DroppedOldest)
        val dropped = state as InkUndoState.DroppedOldest
        assertEquals(3, dropped.undoDepth)
        assertEquals(0, dropped.redoDepth)
        assertEquals(1, dropped.dropped)
        // 最旧的「1」被挤出，现存自底向上为 2、3、4，栈顶为 4。
        assertEquals(listOf("2", "3", "4"), stack.undoRecords().map { it.strokeIds.first() })
        assertEquals(3, stack.undoDepth)
        assertTrue(stack.redoRecords().isEmpty())
        assertEquals("4", stack.undoRecords().last().strokeIds.first())
    }

    @Test
    fun `撤销后再记录 重做栈被清空`() {
        val stack = InkUndoStack()
        stack.record(stroke("A"))
        val undone = stack.undo()
        assertTrue("撤销后撤销栈空、重做栈非空，应为 Redoable 态，实际 $undone",
            undone is InkUndoState.Redoable)
        assertEquals(1, (undone as InkUndoState.Redoable).redoDepth)

        val state = stack.record(stroke("B"))
        val undoable = requireUndoable(state)
        // 撤销已把 A 移入重做栈、撤销栈清零；再记录 B 只压一条 → 深度 1（旧期望 2 算错栈位）。
        assertEquals(1, undoable.undoDepth)
        assertEquals(0, undoable.redoDepth)
        assertTrue(stack.redoRecords().isEmpty())
    }

    @Test
    fun `空栈撤销拒绝无可撤销 栈保持为空`() {
        val stack = InkUndoStack()
        val state = stack.undo()

        assertTrue("应为 Rejected 拒绝态，实际 $state", state is InkUndoState.Rejected)
        val rejected = state as InkUndoState.Rejected
        assertEquals(InkUndoRejectReason.NO_UNDO, rejected.reason)
        assertEquals(0, stack.undoDepth)
        assertEquals(0, stack.redoDepth)
    }

    @Test
    fun `空重做栈重做拒绝无可重做 撤销栈不变`() {
        val stack = InkUndoStack()
        stack.record(stroke("A"))
        val state = stack.redo()

        assertTrue("应为 Rejected 拒绝态，实际 $state", state is InkUndoState.Rejected)
        val rejected = state as InkUndoState.Rejected
        assertEquals(InkUndoRejectReason.NO_REDO, rejected.reason)
        assertEquals(1, stack.undoDepth)
        assertEquals(0, stack.redoDepth)
    }

    @Test
    fun `撤销重做往返 栈顶归位`() {
        val stack = InkUndoStack()
        stack.record(stroke("A"))
        stack.record(stroke("B"))

        val undone = stack.undo()
        requireUndoable(undone)
        assertEquals(listOf("B"), stack.redoRecords().map { it.strokeIds.first() })
        assertEquals(listOf("A"), stack.undoRecords().map { it.strokeIds.first() })

        val redone = stack.redo()
        requireUndoable(redone)
        assertEquals(listOf("A", "B"), stack.undoRecords().map { it.strokeIds.first() })
        assertTrue(stack.redoRecords().isEmpty())
    }

    @Test
    fun `空 id 落笔记录拒绝非法 栈不入栈`() {
        val stack = InkUndoStack()
        val state = stack.record(InkOperation.stroke(emptyList()))

        assertTrue("应为 Rejected 拒绝态，实际 $state", state is InkUndoState.Rejected)
        val rejected = state as InkUndoState.Rejected
        assertEquals(InkUndoRejectReason.ILLEGAL_OPERATION, rejected.reason)
        assertEquals(0, stack.undoDepth)
    }

    @Test
    fun `空白串与重复 id 均拒绝非法`() {
        val stack = InkUndoStack()

        val blank = stack.record(InkOperation.stroke(listOf(" ")))
        assertTrue("空白串应为 Rejected，实际 $blank", blank is InkUndoState.Rejected)
        assertEquals(InkUndoRejectReason.ILLEGAL_OPERATION,
            (blank as InkUndoState.Rejected).reason)

        val dup = stack.record(InkOperation.stroke(listOf("x", "x")))
        assertTrue("重复 id 应为 Rejected，实际 $dup", dup is InkUndoState.Rejected)
        assertEquals(InkUndoRejectReason.ILLEGAL_OPERATION,
            (dup as InkUndoState.Rejected).reason)

        assertEquals(0, stack.undoDepth)
    }

    @Test
    fun `清空操作允许空 id 作为单体记录入栈`() {
        val stack = InkUndoStack()
        val state = stack.record(InkOperation.clear())

        val undoable = requireUndoable(state)
        assertTrue(undoable.last.isClear)
        assertEquals(InkOpType.CLEAR, undoable.last.type)
        assertEquals(1, stack.undoDepth)
    }

    @Test
    fun `默认栈深上限取源码常量 不自拟步数`() {
        assertEquals(InkUndoConfig.DEFAULT_MAX_DEPTH, InkUndoConfig.Default.maxDepth)
    }
}
