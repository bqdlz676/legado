package io.legado.app.core.ink

/**
 * 墨迹操作撤销 / 重做双栈纯 JVM 裁决器（core 侧纯函数流转：只做入栈、移栈、裁剪与显式拒绝，
 * 不引 Android / ui 类型，不抛检查异常，所有边界进 [InkUndoState] sealed 分支）。
 *
 * 〔口径〕同一序列 + 同一配置逐次复现同一栈位，不读系统时钟、不接平台随机源。双栈约定：
 * 新操作压撤销栈并清空重做栈；撤销把撤销栈顶移到重做栈；重做把重做栈顶移回撤销栈；
 * 两侧为空时对应动作落拒绝态且栈不变；撤销栈超 [InkUndoConfig.maxDepth] 丢最旧并标 `dropped`。
 *
 * 〔不变量〕① 重做栈只在撤销 / 重做流转中产生，任何新记录立即清空；② 一条记录要么在撤销栈、
 * 要么在重做栈，不重复挂两栈；③ 拒绝态返回时两栈原样不动；④ 裁剪只丢最旧，栈顶次序保持。
 */
class InkUndoStack(
    /** 栈深与阈值配置；默认 [InkUndoConfig.Default]。 */
    private val config: InkUndoConfig = InkUndoConfig.Default,
) {

    /** 撤销栈：栈尾为栈顶，越靠近尾端越新。 */
    private var undo: List<InkOperation> = emptyList()

    /** 重做栈：栈尾为栈顶，撤销时从撤销栈顶搬入。 */
    private var redo: List<InkOperation> = emptyList()

    /** 当前撤销栈深度（现存记录数）；供上层与单测复核，不暴露可变内部列表。 */
    val undoDepth: Int get() = undo.size

    /** 当前重做栈深度（现存记录数）；供上层与单测复核。 */
    val redoDepth: Int get() = redo.size

    /**
     * 取撤销栈记录的只读副本（自底向上）；供接线层留痕与单测核对裁剪结果，外部改不动内部栈。
     *
     * @return 撤销栈记录副本，顺序为最早 → 最新。
     */
    fun undoRecords(): List<InkOperation> = undo.toList()

    /**
     * 取重做栈记录的只读副本（自底向上）；供接线层留痕与单测核对。
     *
     * @return 重做栈记录副本，顺序为最早搬入 → 最新搬入。
     */
    fun redoRecords(): List<InkOperation> = redo.toList()

    /**
     * 事件入口：按事件类型分派到记录 / 撤销 / 重做；封闭分支穷尽 [InkUndoEvent]。
     *
     * @param event 待处理事件。
     * @return 流转后的 sealed 结论，见 [InkUndoState] 五分支。
     */
    fun dispatch(event: InkUndoEvent): InkUndoState = when (event) {
        is InkUndoEvent.Record -> record(event.op)
        InkUndoEvent.Undo -> undo()
        InkUndoEvent.Redo -> redo()
    }

    /**
     * 记录一条新操作：压入撤销栈并清空重做栈；超栈深丢最旧并标 `dropped`。
     *
     * @param op 待入栈操作；非法记录落 [InkUndoState.Rejected] 且栈不变。
     * @return 成功落 [InkUndoState.Undoable] 或 [InkUndoState.DroppedOldest]，非法落拒绝态。
     */
    fun record(op: InkOperation): InkUndoState {
        val issue = validate(op)
        if (issue != null) {
            return InkUndoState.Rejected(
                reason = issue,
                detail = "操作非法：type=${op.type}, ids=${op.strokeIds}，未入栈",
            )
        }

        undo = undo + op
        redo = emptyList()

        val excess = undo.size - config.maxDepth
        if (excess > 0) {
            undo = undo.drop(excess)
            return InkUndoState.DroppedOldest(
                undoDepth = undo.size,
                redoDepth = 0,
                dropped = excess,
                last = undo.last(),
            )
        }
        return InkUndoState.Undoable(undoDepth = undo.size, redoDepth = 0, last = undo.last())
    }

    /**
     * 撤销一步：撤销栈顶移到重做栈；撤销栈为空时落 [InkUndoRejectReason.NO_UNDO] 且栈不变。
     *
     * @return 撤销后按两栈深度落 [InkUndoState.Undoable] / [InkUndoState.Redoable]，空栈落拒绝态。
     */
    fun undo(): InkUndoState {
        if (undo.isEmpty()) {
            return InkUndoState.Rejected(
                reason = InkUndoRejectReason.NO_UNDO,
                detail = "撤销栈为空：无可撤销操作，redoDepth=$redoDepth",
            )
        }
        val top = undo.last()
        undo = undo.dropLast(1)
        redo = redo + top
        return snapshot()
    }

    /**
     * 重做一步：重做栈顶移回撤销栈；重做栈为空时落 [InkUndoRejectReason.NO_REDO] 且栈不变。
     *
     * @return 重做后落 [InkUndoState.Undoable]，空重做栈落拒绝态。
     */
    fun redo(): InkUndoState {
        if (redo.isEmpty()) {
            return InkUndoState.Rejected(
                reason = InkUndoRejectReason.NO_REDO,
                detail = "重做栈为空：无可重做操作，undoDepth=$undoDepth",
            )
        }
        val top = redo.last()
        redo = redo.dropLast(1)
        undo = undo + top
        return snapshot()
    }

    /**
     * 取当前栈位结论（不改栈）；供上层只读观察与单测核对当前分支。
     *
     * @return 两栈皆空落 [InkUndoState.Empty]；撤销栈空落 [InkUndoState.Redoable]；
     * 其余落 [InkUndoState.Undoable]。
     */
    fun state(): InkUndoState = snapshot()

    /**
     * 按当前两栈深度推导当前结论；不改动栈。
     *
     * @return 两栈皆空落 [InkUndoState.Empty]；撤销栈空落 [InkUndoState.Redoable]；
     * 其余落 [InkUndoState.Undoable]。
     */
    private fun snapshot(): InkUndoState = when {
        undo.isEmpty() && redo.isEmpty() -> InkUndoState.Empty
        undo.isEmpty() -> InkUndoState.Redoable(undoDepth = 0, redoDepth = redo.size)
        else -> InkUndoState.Undoable(
            undoDepth = undo.size,
            redoDepth = redo.size,
            last = undo.last(),
        )
    }

    /**
     * 操作校验：落笔 / 擦除须非空、无空白串、无重复；清空允许空列表，带 id 时同样查空白与重复。
     *
     * @return 非法原因码；合法返回 `null`。
     */
    private fun validate(op: InkOperation): InkUndoRejectReason? {
        val ids = op.strokeIds
        if (op.type != InkOpType.CLEAR && ids.isEmpty()) {
            return InkUndoRejectReason.ILLEGAL_OPERATION
        }
        if (ids.any { it.isBlank() }) {
            return InkUndoRejectReason.ILLEGAL_OPERATION
        }
        if (ids.distinct().size != ids.size) {
            return InkUndoRejectReason.ILLEGAL_OPERATION
        }
        return null
    }
}
