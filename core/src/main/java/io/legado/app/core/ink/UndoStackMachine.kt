package io.legado.app.core.ink

/**
 * 画板操作撤销 / 重做栈纯函数裁决器（core 侧：只做入栈、合并、移栈、裁剪与显式拒绝，
 * 不引 Android / ui 类型，不抛检查异常，所有边界进 [UndoStackState] sealed 分支）。
 *
 * 〔纯函数口径〕入口 [initial] / [reduce] / [push] / [undo] / [redo] 均不吃可变成员：同一模型
 * 加同一入参逐次复现同一结论；条目列严格保输入序，流转只在列表下标间进行，结果次序按下标重算，
 * 不依赖 hash 序；本件不读系统时钟、不接平台随机源。
 *
 * 〔不变量〕① 重做栈只在撤销 / 重做流转中产生，任何新入栈立即清空；② 一条条目要么在撤销栈、
 * 要么在重做栈，不重复挂两栈；③ 拒绝态返回时模型原样不动；④ 超容量只丢最旧端条目，栈顶次序保持。
 *
 * 〔校验顺序〕容量为零 → 合并窗口非法 → 操作标识空；任一闸未过即落对应 [UndoStackState.Rejected]
 * 分支，非法入参随拒绝态回显，不静默夹取、不裸抛、不留空白态。
 */
object UndoStackMachine {

    /**
     * 一次流转结论：流转后的不可变模型 + 封闭状态分支。
     *
     * @param model 流转后的模型；拒绝态与流转前一致。
     * @param state 封闭结论，见 [UndoStackState] 六分支。
     */
    data class Result(val model: UndoStackModel, val state: UndoStackState)

    /**
     * 构造初始模型：双栈为空，序号从 1 起，结论为 [UndoStackState.Idle]。
     *
     * @param config 阈值配置，默认 [UndoStackConfig.Default]。
     * @return 初始模型与空闲态结论。
     */
    fun initial(config: UndoStackConfig = UndoStackConfig.Default): Result {
        val model = UndoStackModel(undo = emptyList(), redo = emptyList(), nextSeq = 1L, config = config)
        return Result(model, UndoStackState.Idle(model))
    }

    /**
     * 事件分派：按事件类型转到入栈 / 撤销 / 重做入口；封闭分支穷尽 [UndoStackEvent]。
     *
     * @param model 当前模型。
     * @param event 待处理事件。
     * @return 流转后的 [Result]。
     */
    fun reduce(model: UndoStackModel, event: UndoStackEvent): Result = when (event) {
        is UndoStackEvent.Push -> push(model, event.strokeId, event.timestampMs, event.type)
        UndoStackEvent.Undo -> undo(model)
        UndoStackEvent.Redo -> redo(model)
    }

    /**
     * 记录一条新操作：先过容量 / 窗口 / 标识三道闸；同笔画且时间差在窗口内并入栈顶（不新增栈深），
     * 否则新入栈；入栈清空重做栈；超容量从最旧端裁剪。
     *
     * @param model 当前模型。
     * @param strokeId 笔画标识；[UndoOpType.CLEAR] 允许为空，其余类型须非空白串。
     * @param timestampMs 时间戳毫秒，上层传入。
     * @param type 操作类型。
     * @return 成功落 [UndoStackState.Pushed] / [UndoStackState.Merged]，非法落拒绝态且模型不变。
     */
    fun push(
        model: UndoStackModel,
        strokeId: String,
        timestampMs: Long,
        type: UndoOpType,
    ): Result {
        if (model.config.capacity <= 0) {
            return reject(
                model,
                UndoRejectReason.CAPACITY_ZERO,
                "容量为零：上限 ${model.config.capacity} ≤ 0，条目无可容纳空间，模型原样不动",
            )
        }
        if (model.config.mergeWindowMs < 0) {
            return reject(
                model,
                UndoRejectReason.INVALID_WINDOW,
                "合并窗口非法：窗口 ${model.config.mergeWindowMs}ms 为负值，模型原样不动",
            )
        }
        if (type != UndoOpType.CLEAR && strokeId.isBlank()) {
            return reject(
                model,
                UndoRejectReason.EMPTY_ID,
                "操作标识空：type=$type 的笔画标识为空白串，未入栈，模型原样不动",
            )
        }

        val top = model.undo.lastOrNull()
        if (top != null && canMerge(top, strokeId, type, timestampMs, model.config.mergeWindowMs)) {
            val merged = top.copy(timestampMs = timestampMs)
            val newUndo = model.undo.dropLast(1) + merged
            val newModel = model.copy(undo = newUndo, redo = emptyList())
            return Result(newModel, UndoStackState.Merged(newModel, mergedSeq = top.seq, entry = merged))
        }

        val entry = UndoStackEntry(
            seq = model.nextSeq,
            strokeId = strokeId,
            timestampMs = timestampMs,
            type = type,
        )
        val appended = model.undo + entry
        val trimmed = trimOldest(appended, model.config.capacity)
        val newModel = model.copy(undo = trimmed, redo = emptyList(), nextSeq = model.nextSeq + 1)
        return Result(newModel, UndoStackState.Pushed(newModel, entry))
    }

    /**
     * 撤销一步：撤销栈顶移到重做栈；撤销栈为空时落 [UndoRejectReason.NO_UNDO] 且模型不变。
     *
     * @param model 当前模型。
     * @return 撤销后落 [UndoStackState.Undone]，空栈落拒绝态。
     */
    fun undo(model: UndoStackModel): Result {
        val top = model.undo.lastOrNull() ?: return reject(
            model,
            UndoRejectReason.NO_UNDO,
            "无可用撤销：撤销栈为空，redoDepth=${model.redo.size}，模型原样不动",
        )
        val newModel = model.copy(undo = model.undo.dropLast(1), redo = model.redo + top)
        return Result(newModel, UndoStackState.Undone(newModel, top))
    }

    /**
     * 重做一步：重做栈顶移回撤销栈；重做栈为空时落 [UndoRejectReason.NO_REDO] 且模型不变。
     *
     * @param model 当前模型。
     * @return 重做后落 [UndoStackState.Redone]，空重做栈落拒绝态。
     */
    fun redo(model: UndoStackModel): Result {
        val top = model.redo.lastOrNull() ?: return reject(
            model,
            UndoRejectReason.NO_REDO,
            "无可用重做：重做栈为空，undoDepth=${model.undo.size}，模型原样不动",
        )
        val newModel = model.copy(undo = model.undo + top, redo = model.redo.dropLast(1))
        return Result(newModel, UndoStackState.Redone(newModel, top))
    }

    /**
     * 判定是否并入栈顶：同标识、同类型、时间不倒退且差值落在合并窗口内。
     *
     * @param top 当前撤销栈顶条目。
     * @param strokeId 待入栈标识。
     * @param type 待入栈类型。
     * @param timestampMs 待入栈时间戳毫秒。
     * @param windowMs 合并窗口毫秒。
     * @return 可合并返回 `true`；跨窗口、异标识、异类型或时间倒退均返回 `false`。
     */
    private fun canMerge(
        top: UndoStackEntry,
        strokeId: String,
        type: UndoOpType,
        timestampMs: Long,
        windowMs: Long,
    ): Boolean = top.strokeId == strokeId &&
        top.type == type &&
        timestampMs >= top.timestampMs &&
        timestampMs - top.timestampMs <= windowMs

    /**
     * 超容量裁剪：条目数超出上限时从最旧端（列表首端）裁去多余条目，栈顶次序保持。
     *
     * @param entries 入栈后的条目列。
     * @param capacity 容量上限。
     * @return 裁剪后的条目列；未超上限原样返回。
     */
    private fun trimOldest(entries: List<UndoStackEntry>, capacity: Int): List<UndoStackEntry> {
        val excess = entries.size - capacity
        return if (excess > 0) entries.drop(excess) else entries
    }

    /**
     * 构造拒绝结论：模型原样回带，原因码与定位说明随附，不静默降级。
     *
     * @param model 拒绝前模型。
     * @param reason 拒绝原因码。
     * @param detail 非空定位说明。
     * @return 拒绝态结论。
     */
    private fun reject(model: UndoStackModel, reason: UndoRejectReason, detail: String): Result =
        Result(model, UndoStackState.Rejected(model, reason, detail))
}
