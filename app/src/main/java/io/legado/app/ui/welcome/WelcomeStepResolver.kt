package io.legado.app.ui.welcome

/**
 * 首次启动引导步骤归约器 · 纯函数（无状态、无平台依赖，普通 JVM 单测可直调）。
 *
 * 为什么存在：[WelcomeStepState] 只钉出口形状与事件；本件把可迁移规则收成一组无状态纯
 * 函数——按当前在途步与事件落「在途推进 / 末步收尾 / 跳过置完成 / 拒绝」分支。同一输入两次
 * 归约逐字段一致：不读时钟、不用随机数、不持有可变累积态；只做整数比较与固定集合追加，
 * 不依赖集合 hash 序。
 *
 * 边界口径：总数非正 / 索引负 / 索引越界 / 隔步操作 / 已收尾 → [WelcomeStepState.Rejected]
 * 带原因码；重复提交同一批已完成步幂等吸收，不重复计数；其余按推进 / 收尾出口分流，
 * 不静默改写输入、不出降级默认空态。
 */
object WelcomeStepResolver {

    /**
     * 起始状态：流程从第 0 步起，已完成与跳过集合为空。
     *
     * @param totalSteps 引导步骤总数；≤0 走 [WelcomeStepRejectReason.STEP_COUNT_ZERO]。
     * @return 第 0 步的 [WelcomeStepState.Active]，或入口拒绝态。
     */
    fun start(totalSteps: Int): WelcomeStepState {
        if (totalSteps <= 0) {
            return rejected(
                currentIndex = 0,
                totalSteps = totalSteps,
                reason = WelcomeStepRejectReason.STEP_COUNT_ZERO,
                detail = "步骤总数非正：totalSteps=$totalSteps（须 >0）",
            )
        }
        return WelcomeStepState.Active(
            currentIndex = 0,
            totalSteps = totalSteps,
            completed = emptyList(),
            skipped = emptyList(),
            trace = WelcomeStepTrace(
                action = WelcomeStepAction.INITIAL,
                fromIndex = 0,
                toIndex = 0,
                note = "引导起始，共 $totalSteps 步",
            ),
        )
    }

    /**
     * 归约一轮事件：在途态按事件推进，收尾态拒后续事件，拒绝态保持原拒绝不再二次归约。
     *
     * @param prior 上一轮状态；非空，起始态取 [start]。
     * @param event 本轮完成 / 跳过事件。
     * @return 新步骤状态 + 本轮留痕；拒绝分支回带原因码与说明。
     */
    fun resolve(prior: WelcomeStepState, event: WelcomeStepEvent): WelcomeStepState {
        return when (prior) {
            is WelcomeStepState.Rejected -> prior
            is WelcomeStepState.Finished -> rejected(
                currentIndex = prior.currentIndex,
                totalSteps = prior.totalSteps,
                reason = WelcomeStepRejectReason.ALREADY_FINISHED,
                detail = "结课标记已存在：引导已收尾，事件 $event 不再归约",
            )
            is WelcomeStepState.Active -> advance(prior, event)
        }
    }

    /** 在途态闸门与分流。 */
    private fun advance(
        state: WelcomeStepState.Active,
        event: WelcomeStepEvent,
    ): WelcomeStepState {
        if (state.totalSteps <= 0) {
            return rejected(
                currentIndex = state.currentIndex,
                totalSteps = state.totalSteps,
                reason = WelcomeStepRejectReason.STEP_COUNT_ZERO,
                detail = "步骤总数非正：totalSteps=${state.totalSteps}（须 >0）",
            )
        }
        if (state.currentIndex < 0) {
            return rejected(
                currentIndex = state.currentIndex,
                totalSteps = state.totalSteps,
                reason = WelcomeStepRejectReason.STEP_INDEX_NEGATIVE,
                detail = "当前步骤索引为负：currentIndex=${state.currentIndex}（须 ≥0）",
            )
        }
        if (state.currentIndex >= state.totalSteps) {
            return rejected(
                currentIndex = state.currentIndex,
                totalSteps = state.totalSteps,
                reason = WelcomeStepRejectReason.STEP_INDEX_OUT_OF_RANGE,
                detail = "当前索引越过末步：currentIndex=${state.currentIndex}（须 < ${state.totalSteps}）",
            )
        }

        val eventIndex = when (event) {
            is WelcomeStepEvent.Complete -> event.stepIndex
            is WelcomeStepEvent.Skip -> event.stepIndex
        }
        if (eventIndex < 0) {
            return rejected(
                currentIndex = state.currentIndex,
                totalSteps = state.totalSteps,
                reason = WelcomeStepRejectReason.STEP_INDEX_NEGATIVE,
                detail = "事件步骤索引为负：stepIndex=$eventIndex（须 ≥0）",
            )
        }
        if (eventIndex >= state.totalSteps) {
            return rejected(
                currentIndex = state.currentIndex,
                totalSteps = state.totalSteps,
                reason = WelcomeStepRejectReason.STEP_INDEX_OUT_OF_RANGE,
                detail = "事件索引越过末步：stepIndex=$eventIndex（须 < ${state.totalSteps}）",
            )
        }
        // 幂等吸收优先于隔步闸：同一已完成 / 已跳过步重复提交不重复计数，也不按隔步拒绝。
        if (event is WelcomeStepEvent.Complete && state.completed.contains(eventIndex)) {
            return state.copy(
                trace = WelcomeStepTrace(
                    action = WelcomeStepAction.DUPLICATE,
                    fromIndex = eventIndex,
                    toIndex = eventIndex,
                    note = "步骤 $eventIndex 已在已完成集合中，重复提交幂等吸收",
                ),
            )
        }
        if (event is WelcomeStepEvent.Skip && state.skipped.contains(eventIndex)) {
            return state.copy(
                trace = WelcomeStepTrace(
                    action = WelcomeStepAction.DUPLICATE,
                    fromIndex = eventIndex,
                    toIndex = eventIndex,
                    note = "步骤 $eventIndex 已在跳过集合中，重复跳过幂等吸收",
                ),
            )
        }
        if (eventIndex != state.currentIndex) {
            return rejected(
                currentIndex = state.currentIndex,
                totalSteps = state.totalSteps,
                reason = WelcomeStepRejectReason.EVENT_INDEX_MISMATCH,
                detail = "事件指向步 $eventIndex 与当前步 ${state.currentIndex} 不一致，禁止隔步操作",
            )
        }

        return when (event) {
            is WelcomeStepEvent.Complete -> complete(state, eventIndex)
            is WelcomeStepEvent.Skip -> skip(state, eventIndex)
        }
    }

    /** 完成当前步：已完成集合追加该步；重复提交幂等吸收，不重复计数。 */
    private fun complete(
        state: WelcomeStepState.Active,
        stepIndex: Int,
    ): WelcomeStepState {
        if (state.completed.contains(stepIndex)) {
            return state.copy(
                trace = WelcomeStepTrace(
                    action = WelcomeStepAction.DUPLICATE,
                    fromIndex = stepIndex,
                    toIndex = stepIndex,
                    note = "步骤 $stepIndex 已在已完成集合中，重复提交幂等吸收",
                ),
            )
        }
        val newCompleted: List<Int> = state.completed + stepIndex
        val newSkipped: List<Int> = state.skipped - stepIndex
        return finishOrAdvance(
            state = state,
            stepIndex = stepIndex,
            newCompleted = newCompleted,
            newSkipped = newSkipped,
            action = WelcomeStepAction.ADVANCED,
            notePrefix = "完成步骤 $stepIndex",
        )
    }

    /** 跳过当前步：该步后置为已完成并记入跳过集合；重复跳过幂等吸收。 */
    private fun skip(
        state: WelcomeStepState.Active,
        stepIndex: Int,
    ): WelcomeStepState {
        if (state.skipped.contains(stepIndex)) {
            return state.copy(
                trace = WelcomeStepTrace(
                    action = WelcomeStepAction.DUPLICATE,
                    fromIndex = stepIndex,
                    toIndex = stepIndex,
                    note = "步骤 $stepIndex 已在跳过集合中，重复跳过幂等吸收",
                ),
            )
        }
        val newCompleted: List<Int> =
            if (state.completed.contains(stepIndex)) state.completed else state.completed + stepIndex
        val newSkipped: List<Int> = state.skipped + stepIndex
        return finishOrAdvance(
            state = state,
            stepIndex = stepIndex,
            newCompleted = newCompleted,
            newSkipped = newSkipped,
            action = WelcomeStepAction.SKIPPED,
            notePrefix = "跳过步骤 $stepIndex 并置为已完成",
        )
    }

    /** 末步收尾：落 [WelcomeStepState.Finished] 哨兵态；其余按序推进到下一步。 */
    private fun finishOrAdvance(
        state: WelcomeStepState.Active,
        stepIndex: Int,
        newCompleted: List<Int>,
        newSkipped: List<Int>,
        action: WelcomeStepAction,
        notePrefix: String,
    ): WelcomeStepState {
        val isLastStep = stepIndex == state.totalSteps - 1
        if (isLastStep) {
            return WelcomeStepState.Finished(
                currentIndex = state.totalSteps,
                totalSteps = state.totalSteps,
                completed = newCompleted,
                skipped = newSkipped,
                trace = WelcomeStepTrace(
                    action = WelcomeStepAction.FINISHED,
                    fromIndex = stepIndex,
                    toIndex = state.totalSteps,
                    note = "$notePrefix，末步完成，引导收尾",
                ),
            )
        }
        return WelcomeStepState.Active(
            currentIndex = stepIndex + 1,
            totalSteps = state.totalSteps,
            completed = newCompleted,
            skipped = newSkipped,
            trace = WelcomeStepTrace(
                action = action,
                fromIndex = stepIndex,
                toIndex = stepIndex + 1,
                note = "$notePrefix，推进到步骤 ${stepIndex + 1}",
            ),
        )
    }

    /** 统一构造拒绝态，留痕动作固定 [WelcomeStepAction.REJECTED]。 */
    private fun rejected(
        currentIndex: Int,
        totalSteps: Int,
        reason: WelcomeStepRejectReason,
        detail: String,
    ): WelcomeStepState.Rejected = WelcomeStepState.Rejected(
        currentIndex = currentIndex,
        totalSteps = totalSteps,
        reason = reason,
        detail = detail,
        trace = WelcomeStepTrace(
            action = WelcomeStepAction.REJECTED,
            fromIndex = currentIndex,
            toIndex = currentIndex,
            note = detail,
        ),
    )
}
