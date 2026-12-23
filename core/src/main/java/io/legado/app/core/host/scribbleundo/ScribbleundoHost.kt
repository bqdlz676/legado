package io.legado.app.core.host.scribbleundo

/**
 * 笔画撤销栈宿主（纯 JVM，无渲染、无 IO、无系统时钟、无协程）。
 *
 * 栈语义：
 * - 当前栈 [active] 放正在展示的笔画，栈顶为最后一笔。
 * - 重做栈 [redoStack] 放被撤销的笔画；撤销时顶入，重做时顶出。
 * - 新笔画入栈即清空重做栈：新动作作废历史分支，这是标准撤销模型。
 *
 * 状态口径：
 * - 笔画 id 或触点数为负：进 Failed，报告归零位。
 * - 当前栈空：进 Empty。
 * - 重做栈非空：进 Degraded（存在可回退分支）。
 * - 其余进 Ready。
 */
class ScribbleundoHost {

    private val active = ArrayDeque<StrokeRecord>()
    private val redoStack = ArrayDeque<StrokeRecord>()
    private val recorder = ScribbleundoStatsRecorder()
    private var initialized = false
    private var totalPushed = 0
    private var lastUndoneId = -1
    private var last: UndoOutcome = emptyOutcome()

    /** 投递一个栈操作事件，返回迁移回执。 */
    fun accept(event: UndoEvent): UndoOutcome = when (event) {
        is UndoEvent.Push -> push(event.id, event.pointCount)
        is UndoEvent.Undo -> undo()
        is UndoEvent.Redo -> redo()
        is UndoEvent.Reset -> onReset()
    }

    /** 新写一笔：校验后入当前栈并清空重做栈。 */
    fun push(id: Int, pointCount: Int): UndoOutcome {
        recorder.recordPush()
        if (id < 0 || pointCount < 0) {
            recorder.recordInvalid()
            initialized = true
            last = UndoOutcome(emptyReport(), UndoMark.INVALID, "stroke id or point count negative")
            return last
        }
        redoStack.clear()
        active.addLast(StrokeRecord(id, pointCount))
        totalPushed++
        initialized = true
        last = buildOutcome(UndoMark.OK, "")
        return last
    }

    /** 撤销一笔：当前栈顶移入重做栈；栈空则记 NO_UNDO。 */
    fun undo(): UndoOutcome {
        if (active.isEmpty()) {
            recorder.recordNoUndo()
            initialized = true
            last = buildOutcome(UndoMark.NO_UNDO, "nothing to undo")
            return last
        }
        val popped = active.removeLast()
        redoStack.addLast(popped)
        lastUndoneId = popped.id
        recorder.recordUndo()
        initialized = true
        last = buildOutcome(UndoMark.OK, "")
        return last
    }

    /** 重做一笔：重做栈顶移回当前栈；重做栈空则记 NO_REDO。 */
    fun redo(): UndoOutcome {
        if (redoStack.isEmpty()) {
            recorder.recordNoRedo()
            initialized = true
            last = buildOutcome(UndoMark.NO_REDO, "nothing to redo")
            return last
        }
        val popped = redoStack.removeLast()
        active.addLast(popped)
        recorder.recordRedo()
        initialized = true
        last = buildOutcome(UndoMark.OK, "")
        return last
    }

    /** 当前栈只读回执。 */
    fun state(): UndoOutcome = last

    /** 当前宿主显式状态。 */
    fun stage(): UndoStage = when {
        !initialized -> UndoStage.Empty
        last.mark == UndoMark.INVALID -> UndoStage.Failed
        active.isEmpty() -> UndoStage.Empty
        redoStack.isNotEmpty() -> UndoStage.Degraded
        else -> UndoStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ScribbleundoStats = recorder.snapshot()

    private fun buildOutcome(mark: UndoMark, reason: String): UndoOutcome {
        if (redoStack.isNotEmpty()) recorder.recordDegraded()
        val report = UndoReport(
            currentCount = active.size,
            undoable = active.isNotEmpty(),
            redoable = redoStack.isNotEmpty(),
            lastUndoneId = lastUndoneId,
            totalPushed = totalPushed,
        )
        return UndoOutcome(report = report, mark = mark, reason = reason)
    }

    private fun onReset(): UndoOutcome {
        active.clear()
        redoStack.clear()
        totalPushed = 0
        lastUndoneId = -1
        initialized = false
        last = emptyOutcome()
        return last
    }

    private fun emptyReport(): UndoReport = UndoReport(
        currentCount = 0,
        undoable = false,
        redoable = false,
        lastUndoneId = -1,
        totalPushed = 0,
    )

    private fun emptyOutcome(): UndoOutcome = UndoOutcome(
        report = emptyReport(),
        mark = UndoMark.OK,
        reason = "",
    )
}
