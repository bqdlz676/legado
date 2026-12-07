package io.legado.app.ui.highlight

/**
 * 一次迁移的结果信封：除下一态外，显式回报两类淘汰条数，淘汰不静默。
 *
 * 为什么存在：栈满淘汰最旧与过期淘汰都不能只改栈不记账；消费方（ViewModel / 提示层）需要
 * 知道本次迁移挤掉了多少旧记录、多少过期记录，才能核对条数守恒并给出对应提示。
 *
 * @property state 迁移后的下一态；拒绝态原样落在 [state] 内，淘汰条数为 0。
 * @property evictedDepth 栈深超限淘汰的最旧记录条数；未超限为 0。
 * @property evictedExpired 按存活时长淘汰的过期记录条数；无过期为 0。
 */
data class UndoMachineResult(
    val state: HighlightUndoState,
    val evictedDepth: Int,
    val evictedExpired: Int,
)

/**
 * 高亮删除撤销 / 重做栈状态机：纯函数、零平台依赖，只做记录入栈、撤销、重做与淘汰裁决。
 *
 * 为什么存在：阅读页删除高亮（含批量多选删除）需要可撤销 / 可重做；把「批量合并入栈 →
 * 栈满淘汰最旧 → 撤销弹栈到重做栈 → 重做回压撤销栈 → 新删除清空重做栈」的编排规则从
 * ViewModel 抽成无状态纯函数，同一 `(state, event, 阈值)` 两次调用逐字段一致，不读时钟、
 * 不抛运行时异常、不就地改动入参列表，可在单测里逐分支推演。
 *
 * 〔迁移口径〕
 * - 条目清单为空或条目字段非法 → [UndoRejectReason.ENTRY_EMPTY]，不按空默认栈兜底；
 * - 栈深上限非正 → [UndoRejectReason.DEPTH_LIMIT_NON_POSITIVE]，上限必须为正整数；
 * - 批量条目数超 [HighlightUndoLimits.MAX_BULK_SIZE] → [UndoRejectReason.BULK_OVER_LIMIT]，整批拒绝；
 * - 批量删除合并为一条记录入栈；撤销 / 重做整条搬运，记录内条目原样保留；
 * - 入栈前先按 [HighlightUndoLimits.UNDO_TTL_MILLIS] 淘汰过期记录，再按栈深淘汰最旧记录；
 * - 任何新删除动作清空重做栈；撤销栈空时撤销拒绝，重做栈空时重做拒绝。
 *
 * 〔定序口径〕栈内顺序严格遵循入栈先后；输出列表不依赖 hash 序或输入遍历的偶然次序。
 *
 * 〔纯度边界〕本件不执行真正的数据库删除、不接持久化、不碰 Compose 与视图对象；落库与提示
 * 由外层接线。选区命中既有区间的单次裁决归 [HighlightSpanResolver]，本件不引用其符号。
 */
object HighlightUndoMachine {

    /** 空栈初始态：链路尚未接收任何删除动作。 */
    fun initial(): HighlightUndoState = HighlightUndoState.Empty

    /**
     * 状态迁移主入口：按事件分发到删除、撤销、重做三条纯函数路径。
     *
     * @param state 迁移前状态；拒绝态在撤销 / 重做路径原样透传。
     * @param event 输入事件；时刻由 [HighlightUndoEvent.Deleted.now] 注入。
     * @param depthLimit 撤销栈深上限；默认 [HighlightUndoLimits.MAX_UNDO_DEPTH]。
     * @return 迁移结果信封，携带下一态与两类淘汰条数。
     */
    fun transition(
        state: HighlightUndoState,
        event: HighlightUndoEvent,
        depthLimit: Int = HighlightUndoLimits.MAX_UNDO_DEPTH,
    ): UndoMachineResult = when (event) {
        is HighlightUndoEvent.Deleted -> delete(state, event.entries, event.now, depthLimit)
        HighlightUndoEvent.Undo -> undo(state)
        HighlightUndoEvent.Redo -> redo(state)
    }

    /**
     * 删除入栈路径：校验 → 过期淘汰 → 压入新记录 → 栈深淘汰最旧；新删除清空重做栈。
     *
     * @param state 迁移前状态；拒绝态视为无既有栈，本次删除可重新入栈。
     * @param entries 本次删除条目；顺序即批量顺序，机器不就地改动。
     * @param now 当前时刻（epoch millis），由调用方时钟注入。
     * @param depthLimit 撤销栈深上限；0 或负数拒绝。
     */
    fun delete(
        state: HighlightUndoState,
        entries: List<HighlightDeletedEntry>,
        now: Long,
        depthLimit: Int = HighlightUndoLimits.MAX_UNDO_DEPTH,
    ): UndoMachineResult {
        if (depthLimit <= 0) {
            return reject(
                UndoRejectReason.DEPTH_LIMIT_NON_POSITIVE,
                "栈深上限必须为正整数，收到 $depthLimit"
            )
        }
        if (entries.isEmpty()) {
            return reject(UndoRejectReason.ENTRY_EMPTY, "待删除条目清单为空，无可撤销记录")
        }
        validateEntries(entries)?.let { return reject(UndoRejectReason.ENTRY_EMPTY, it) }
        if (entries.size > HighlightUndoLimits.MAX_BULK_SIZE) {
            return reject(
                UndoRejectReason.BULK_OVER_LIMIT,
                "批量条目 ${entries.size} 超过上限 ${HighlightUndoLimits.MAX_BULK_SIZE}"
            )
        }

        val existing = existingUndoStack(state)
        val alive = existing.filter { it.deletedAt >= now - HighlightUndoLimits.UNDO_TTL_MILLIS }
        val evictedExpired = existing.size - alive.size

        val record = HighlightUndoRecord(
            entries = entries.toList(),
            deletedAt = entries.maxOf { it.deletedAt },
        )
        val pushed = alive + record

        val overflow = pushed.size - depthLimit
        val kept = if (overflow > 0) pushed.drop(overflow) else pushed
        val evictedDepth = if (overflow > 0) overflow else 0

        val next = if (kept.isEmpty()) {
            HighlightUndoState.Empty
        } else {
            HighlightUndoState.Undoable(kept, emptyList())
        }
        return UndoMachineResult(next, evictedDepth, evictedExpired)
    }

    /**
     * 撤销路径：把撤销栈顶记录弹出到重做栈顶；撤销栈空则拒绝。
     *
     * @param state 迁移前状态；撤销栈非空才可迁移。
     */
    fun undo(state: HighlightUndoState): UndoMachineResult = when (state) {
        is HighlightUndoState.Undoable -> {
            val record = state.undoStack.last()
            val undoStack = state.undoStack.dropLast(1)
            val redoStack = state.redoStack + record
            val next = if (undoStack.isEmpty()) {
                HighlightUndoState.RedoOnly(redoStack)
            } else {
                HighlightUndoState.Undoable(undoStack, redoStack)
            }
            UndoMachineResult(next, 0, 0)
        }

        is HighlightUndoState.RedoOnly -> reject(
            UndoRejectReason.NOTHING_TO_UNDO,
            "撤销栈为空，无可撤销记录（当前仅可重做）"
        )

        HighlightUndoState.Empty -> reject(
            UndoRejectReason.NOTHING_TO_UNDO,
            "撤销栈为空，无可撤销记录"
        )

        is HighlightUndoState.Rejected -> UndoMachineResult(state, 0, 0)
    }

    /**
     * 重做路径：把重做栈顶记录压回撤销栈顶；重做栈空则拒绝。
     *
     * @param state 迁移前状态；重做栈非空才可迁移。
     */
    fun redo(state: HighlightUndoState): UndoMachineResult = when (state) {
        is HighlightUndoState.Undoable -> redoFromRedoStack(state.undoStack, state.redoStack)

        is HighlightUndoState.RedoOnly -> redoFromRedoStack(emptyList(), state.redoStack)

        HighlightUndoState.Empty -> reject(
            UndoRejectReason.NOTHING_TO_REDO,
            "重做栈为空，无可重做记录"
        )

        is HighlightUndoState.Rejected -> UndoMachineResult(state, 0, 0)
    }

    /** 重做公共段：弹出重做栈顶记录压回撤销栈顶；重做栈空时拒绝。 */
    private fun redoFromRedoStack(
        undoStack: List<HighlightUndoRecord>,
        redoStack: List<HighlightUndoRecord>,
    ): UndoMachineResult {
        if (redoStack.isEmpty()) {
            return reject(UndoRejectReason.NOTHING_TO_REDO, "重做栈为空，无可重做记录")
        }
        val record = redoStack.last()
        val remainingRedo = redoStack.dropLast(1)
        val nextUndo = undoStack + record
        val next = if (remainingRedo.isEmpty()) {
            HighlightUndoState.Undoable(nextUndo, emptyList())
        } else {
            HighlightUndoState.Undoable(nextUndo, remainingRedo)
        }
        return UndoMachineResult(next, 0, 0)
    }

    /** 取迁移前状态中的撤销栈；重做栈在新删除时按规则清空，拒绝态按空栈处理。 */
    private fun existingUndoStack(state: HighlightUndoState): List<HighlightUndoRecord> =
        when (state) {
            is HighlightUndoState.Undoable -> state.undoStack
            is HighlightUndoState.RedoOnly -> emptyList()
            HighlightUndoState.Empty -> emptyList()
            is HighlightUndoState.Rejected -> emptyList()
        }

    /** 条目字段前置校验；通过返回 null，否则返回人读明细（原因归 [UndoRejectReason.ENTRY_EMPTY]）。 */
    private fun validateEntries(entries: List<HighlightDeletedEntry>): String? {
        entries.forEachIndexed { index, entry ->
            val ordinal = index + 1
            when {
                entry.highlightId.isBlank() ->
                    return "第 $ordinal 条高亮 id 为空或纯空白"
                entry.bookId < 0 ->
                    return "第 $ordinal 条书籍 id 为负：${entry.bookId}"
                entry.start < 0 || entry.end < 0 ->
                    return "第 $ordinal 条偏移下标为负：[${entry.start},${entry.end})"
                entry.end < entry.start ->
                    return "第 $ordinal 条区间倒置：[${entry.start},${entry.end})"
                entry.deletedAt < 0 ->
                    return "第 $ordinal 条删除时刻为负：${entry.deletedAt}"
            }
        }
        return null
    }

    /** 构造拒绝信封：两类淘汰条数均为 0，拒绝态不回退默认栈。 */
    private fun reject(reason: UndoRejectReason, detail: String): UndoMachineResult =
        UndoMachineResult(HighlightUndoState.Rejected(reason, detail), 0, 0)
}
