package io.legado.app.core.shelf

/**
 * 书架批量操作迁移器（纯函数，归功能侧 core）。
 *
 * 〔职责〕把 [ShelfBatchEvent] 逐项迁移到下一个 [ShelfBatchState]：逐项勾选 / 全选 / 反选、
 * 跨组选择、操作发起与二次确认、执行回执归一、超量与边界拒收、重复回执幂等。
 *
 * 〔为什么归 core〕迁移规则是零 android / 零 ui 依赖的纯 JVM 规则，与 [ShelfReducer] 同类，
 * 可在纯 JVM 下单测；视觉侧只发事件、不就地改状态，规则全部收口在这里。
 *
 * 〔不可变承诺〕输入集合不被改写；所有进入状态的集合都经 `toSet()` / `toList()` 快照复制；
 * 同一输入两次迁移结果逐位一致；无 IO、无 clock、无随机、无可变全局。
 */
object ShelfBatchMachine {

    /**
     * 单批选择上限：超过即落 [ShelfBatchState.OverLimitRejected]，不截断、不静默收编。
     *
     * 〔W21 兜底〕规格 `docs/落文-规格切片/切片-10-书架页.md:5-22` 全文为竖排卡片排布与
     * 已读 / 未读进度口径，未给多选批量上限；兜底取 100：交互侧确认弹窗与逐条回执需在一屏内
     * 可读，量级参照既有内核批量件（`core/.../compute/LayoutCacheContract.kt:33` 决策批 64、
     * `core/.../render/InkBurstParticleSystem.kt:345` 粒子批 256）取中位偏上。规格补阈值口径后
     * 以规格为准并回填本锚行。
     */
    const val MAX_BATCH_SIZE: Int = 100

    /** 首帧状态：未选择空态。 */
    fun initial(): ShelfBatchState = ShelfBatchState.Idle

    /**
     * 迁移主入口：当前状态 + 事件 + 当前书架书目 id 全集 → 下一个状态（纯函数，不改写入参）。
     *
     * @param availableIds 当前书架可见书目 id 全集；选择合法性（未知 id / 全选 / 反选）以此为准
     */
    fun reduce(
        state: ShelfBatchState,
        event: ShelfBatchEvent,
        availableIds: Set<String>,
    ): ShelfBatchState = when (event) {
        is ShelfBatchEvent.ToggleSelect -> toggle(state, event.id, availableIds)
        is ShelfBatchEvent.SelectAll -> selectAll(state, event.availableIds, availableIds)
        is ShelfBatchEvent.InvertSelection -> invert(state, event.availableIds, availableIds)
        is ShelfBatchEvent.RequestOp -> requestOp(state, event.op, event.targetGroup)
        ShelfBatchEvent.Confirm -> confirm(state)
        ShelfBatchEvent.Cancel -> cancel(state)
        is ShelfBatchEvent.SubmitReport -> submitReport(state, event.report)
        ShelfBatchEvent.Reset -> ShelfBatchState.Idle
    }

    /**
     * 批次确定性键：操作类型 + 目标分组 + 排序后的选择集拼成；同批重复回执据此留痕对账。
     *
     * 为什么排序后拼接：Set 迭代序不保证，不排序会让同一批键值抖动，对账口径落空。
     */
    fun batchKey(op: ShelfBatchOp, targetGroup: String?, selection: Set<String>): String =
        buildString {
            append(op.name)
            append('|')
            append(targetGroup ?: "")
            append('|')
            append(selection.sorted().joinToString(","))
        }

    /** 逐项勾选 / 取消：锁定态拒改选择；空白 / 未知 id 显式拒收；超量整批拒收。 */
    private fun toggle(
        state: ShelfBatchState,
        id: String,
        availableIds: Set<String>,
    ): ShelfBatchState {
        if (isLocked(state)) return locked(state)
        if (id.isBlank()) {
            return reject(ShelfBatchRejectReason.BLANK_BOOK_ID, "书 id 为空白，拒绝加入选择", state)
        }
        if (id !in availableIds) {
            return reject(
                ShelfBatchRejectReason.UNKNOWN_BOOK_ID,
                "书 id「$id」不在当前书架书目内，拒绝加入选择",
                state,
            )
        }
        val current = currentSelection(state)
        val next = if (id in current) {
            current - id
        } else {
            if (current.size >= MAX_BATCH_SIZE) {
                return overLimit(current.size + 1, state)
            }
            current + id
        }
        return if (next.isEmpty()) {
            ShelfBatchState.Idle
        } else {
            ShelfBatchState.Selecting(next.toSet())
        }
    }

    /** 全选：锁定态拒改；候选须全部在当前书目内；候选超上限整批拒收；空候选回落未选择。 */
    private fun selectAll(
        state: ShelfBatchState,
        candidates: Set<String>,
        availableIds: Set<String>,
    ): ShelfBatchState {
        if (isLocked(state)) return locked(state)
        val unknown = candidates - availableIds
        if (unknown.isNotEmpty()) {
            return reject(
                ShelfBatchRejectReason.UNKNOWN_BOOK_ID,
                "全选候选含不在当前书架书目内的 id：${unknown.sorted().joinToString(", ")}",
                state,
            )
        }
        if (candidates.size > MAX_BATCH_SIZE) {
            return overLimit(candidates.size, state)
        }
        if (candidates.isEmpty()) return ShelfBatchState.Idle
        return ShelfBatchState.Selecting(candidates.toSet())
    }

    /** 反选：锁定态拒改；候选与当前选择集求差；跨组选择合法，机器不按分组键限制选择。 */
    private fun invert(
        state: ShelfBatchState,
        candidates: Set<String>,
        availableIds: Set<String>,
    ): ShelfBatchState {
        if (isLocked(state)) return locked(state)
        val current = currentSelection(state)
        val unknown = candidates - availableIds
        if (unknown.isNotEmpty()) {
            return reject(
                ShelfBatchRejectReason.UNKNOWN_BOOK_ID,
                "反选候选含不在当前书架书目内的 id：${unknown.sorted().joinToString(", ")}",
                state,
            )
        }
        val next = candidates - current
        if (next.size > MAX_BATCH_SIZE) {
            return overLimit(next.size, state)
        }
        if (next.isEmpty()) return ShelfBatchState.Idle
        return ShelfBatchState.Selecting(next.toSet())
    }

    /**
     * 发起操作：仅选择中 / 未选择态受理；空选择拒收；移入分组须带目标分组键。
     * 进入待确认后选择锁定；删除在此落待确认，未确认不得进执行。
     */
    private fun requestOp(
        state: ShelfBatchState,
        op: ShelfBatchOp,
        targetGroup: String?,
    ): ShelfBatchState {
        if (state is ShelfBatchState.Idle) {
            return reject(ShelfBatchRejectReason.EMPTY_SELECTION, "选择集为空，无可执行批次", state)
        }
        if (isLocked(state)) return locked(state)
        val selection = currentSelection(state)
        if (selection.isEmpty()) {
            return reject(ShelfBatchRejectReason.EMPTY_SELECTION, "选择集为空，无可执行批次", state)
        }
        if (op == ShelfBatchOp.MOVE_TO_GROUP && targetGroup.isNullOrBlank()) {
            return reject(
                ShelfBatchRejectReason.BLANK_TARGET_GROUP,
                "移入分组缺少目标分组键，拒绝发起操作",
                state,
            )
        }
        if (selection.size > MAX_BATCH_SIZE) {
            return overLimit(selection.size, state)
        }
        return ShelfBatchState.AwaitingConfirm(
            selectedIds = selection.toSet(),
            op = op,
            targetGroup = targetGroup,
        )
    }

    /** 二次确认：仅待确认态受理，确认后进入执行中并生成批次键。 */
    private fun confirm(state: ShelfBatchState): ShelfBatchState = when (state) {
        is ShelfBatchState.AwaitingConfirm -> ShelfBatchState.Executing(
            selectedIds = state.selectedIds.toSet(),
            op = state.op,
            targetGroup = state.targetGroup,
            batchKey = batchKey(state.op, state.targetGroup, state.selectedIds),
        )
        else -> reject(
            ShelfBatchRejectReason.CONFIRM_NOT_PENDING,
            "确认请求未处于待确认态（当前：${state::class.simpleName}）",
            state,
        )
    }

    /** 取消待确认：保留原选择集回到选择中；非待确认态显式拒收。 */
    private fun cancel(state: ShelfBatchState): ShelfBatchState = when (state) {
        is ShelfBatchState.AwaitingConfirm -> ShelfBatchState.Selecting(state.selectedIds.toSet())
        else -> reject(
            ShelfBatchRejectReason.CANCEL_NOT_PENDING,
            "取消请求未处于待确认态（当前：${state::class.simpleName}）",
            state,
        )
    }

    /**
     * 回执归一：仅执行中态受理；回执须逐条覆盖整批选择、成功失败不重不漏。
     * 同批次已结算后，逐位相同的重复回执幂等原样返回；不一致回执落 [ShelfBatchState.Failed]。
     */
    private fun submitReport(
        state: ShelfBatchState,
        report: ShelfBatchReport,
    ): ShelfBatchState = when (state) {
        is ShelfBatchState.Completed -> settleCompleted(state, report)
        is ShelfBatchState.PartiallyFailed -> settlePartial(state, report)
        is ShelfBatchState.Executing -> settleExecuting(state, report)
        else -> ShelfBatchState.Failed(
            reason = ShelfBatchFailureReason.STATE_CORRUPT,
            message = "执行回执到达时不在执行态（当前：${state::class.simpleName}）",
        )
    }

    /** 执行态回执校验：覆盖不全 / 重号落失败态；无失败条目落全部完成，否则部分失败。 */
    private fun settleExecuting(
        state: ShelfBatchState.Executing,
        report: ShelfBatchReport,
    ): ShelfBatchState {
        val successIds = report.successes.toSet()
        val failureIds = report.failures.map { it.id }.toSet()
        val covered = successIds + failureIds
        when {
            successIds.size != report.successes.size ->
                return corrupt("成功清单含重复 id：${report.successes.groupBy { it }.filterValues { it.size > 1 }.keys}")
            failureIds.size != report.failures.size ->
                return corrupt("失败清单含重复 id：${report.failures.map { it.id }.groupBy { it.id }.filterValues { it.size > 1 }.keys}")
            successIds.intersect(failureIds).isNotEmpty() ->
                return corrupt("同一 id 同时出现在成功与失败清单：${successIds.intersect(failureIds).sorted()}")
            covered != state.selectedIds ->
                return corrupt(
                    "回执覆盖不全：选择 ${state.selectedIds.size} 条，" +
                        "回执覆盖 ${covered.size} 条，缺失 ${(state.selectedIds - covered).sorted()}",
                )
        }
        val failures = report.failures.sortedWith(compareBy({ it.id }, { it.reason }))
        val successes = report.successes.sorted()
        return if (failures.isEmpty()) {
            ShelfBatchState.Completed(successes, state.op, state.batchKey)
        } else {
            ShelfBatchState.PartiallyFailed(successes, failures, state.op, state.batchKey)
        }
    }

    /** 已完成态重复回执：成功清单逐位一致且无失败条目则幂等；不一致判批次已结算。 */
    private fun settleCompleted(
        state: ShelfBatchState.Completed,
        report: ShelfBatchReport,
    ): ShelfBatchState {
        val sameReport = report.successes.sorted() == state.successes && report.failures.isEmpty()
        return if (sameReport) {
            state
        } else {
            alreadySettled("已完成批次收到不一致重复回执（批次键：${state.batchKey}）")
        }
    }

    /** 部分失败态重复回执：成功 / 失败清单逐位一致则幂等；不一致判批次已结算。 */
    private fun settlePartial(
        state: ShelfBatchState.PartiallyFailed,
        report: ShelfBatchReport,
    ): ShelfBatchState {
        val sameSuccess = report.successes.sorted() == state.successes
        val sameFailure = report.failures.sortedWith(compareBy({ it.id }, { it.reason })) == state.failures
        if (sameSuccess && sameFailure) return state
        return alreadySettled("部分失败批次收到不一致重复回执（批次键：${state.batchKey}）")
    }

    /** 选择是否已锁定：待确认起（含执行 / 结果 / 拒绝 / 失败态）不再接受改选择事件。 */
    private fun isLocked(state: ShelfBatchState): Boolean = when (state) {
        is ShelfBatchState.Idle,
        is ShelfBatchState.Selecting,
        -> false
        else -> true
    }

    /** 从可改选择的状态回取选择集；首帧落空集，锁定态不应在改选择分支被读到。 */
    private fun currentSelection(state: ShelfBatchState): Set<String> = when (state) {
        is ShelfBatchState.Selecting -> state.selectedIds
        is ShelfBatchState.AwaitingConfirm -> state.selectedIds
        else -> emptySet()
    }

    /** 锁定态上的改选择操作：显式拒收，保留拒绝前快照。 */
    private fun locked(state: ShelfBatchState): ShelfBatchState.Rejected = reject(
        ShelfBatchRejectReason.SELECTION_LOCKED,
        "当前状态已锁定选择（当前：${state::class.simpleName}），不能再改选择集",
        state,
    )

    /** 组装显式拒绝态；前态引用不做深拷贝（前态本身不可变）。 */
    private fun reject(
        reason: ShelfBatchRejectReason,
        detail: String,
        previous: ShelfBatchState?,
    ): ShelfBatchState.Rejected = ShelfBatchState.Rejected(reason, detail, previous)

    /** 组装超量拒绝态；保留拒绝前快照，选择记忆不被改写。 */
    private fun overLimit(
        attempted: Int,
        previous: ShelfBatchState?,
    ): ShelfBatchState.OverLimitRejected = ShelfBatchState.OverLimitRejected(
        attemptedCount = attempted,
        limit = MAX_BATCH_SIZE,
        reason = "拟选 $attempted 条超过单批上限 $MAX_BATCH_SIZE，整批拒绝不截断",
        previous = previous,
    )

    /** 不变量失守失败态；消息纯文本，不带平台异常类型。 */
    private fun corrupt(message: String): ShelfBatchState.Failed =
        ShelfBatchState.Failed(ShelfBatchFailureReason.STATE_CORRUPT, message)

    /** 批次已结算失败态：重复回填不一致回执，需上层复位后另起批次。 */
    private fun alreadySettled(message: String): ShelfBatchState.Failed =
        ShelfBatchState.Failed(ShelfBatchFailureReason.BATCH_ALREADY_SETTLED, message)
}
