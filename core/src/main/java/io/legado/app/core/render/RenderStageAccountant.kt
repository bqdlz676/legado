package io.legado.app.core.render

/**
 * 单帧渲染阶段记账器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕对账各渲染阶段分配 / 实测耗时，出阶段记录与整帧结论；不测量耗时、不读时钟、不
 * 调度线程。接线层回填样本后注入，本件不 import `android.*` / `io.legado.app.ui.*`。
 *
 * 〔判定顺序〕预算闸 → 空集闸 → 阶段重复闸 → 分配值闸 → 耗时值闸 → 逐阶段记账 → 整帧汇总。
 * 任一非法维度落 [FrameAccountState.InsufficientData]，不抛裸异常、不补默认耗时、不静默
 * 抹掉超支阶段。
 *
 * 〔幂等口径〕纯函数：同一样本集与预算重复记账，状态、字段与事件序列逐项相等；不保留跨帧
 * 可变状态、不依赖哈希序（阶段按 [RenderStage.order] 升序）。
 */
object RenderStageAccountant {

    /**
     * 记账结果：最终状态 + 按序记录的事件序列。
     */
    data class AccountantOutcome(
        val state: FrameAccountState,
        val events: List<FrameAccountEvent>,
    )

    /**
     * 记账便捷入口：只取最终状态。
     *
     * @param samples 本帧阶段样本；空集拒绝。
     * @param budgetMs 整帧预算毫秒；必须为正有限值，缺省参照 [RenderStageThresholds.DEFAULT_FRAME_BUDGET_MS]。
     */
    fun assess(
        samples: List<StageSample>,
        budgetMs: Double = RenderStageThresholds.DEFAULT_FRAME_BUDGET_MS,
    ): FrameAccountState = assessWithEvents(samples, budgetMs).state

    /**
     * 记账全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     */
    fun assessWithEvents(
        samples: List<StageSample>,
        budgetMs: Double = RenderStageThresholds.DEFAULT_FRAME_BUDGET_MS,
    ): AccountantOutcome {
        val events = mutableListOf<FrameAccountEvent>()
        events += FrameAccountEvent.SamplesReceived(samples, budgetMs)

        if (!budgetMs.isFinite() || budgetMs <= 0.0) {
            return insufficient(
                events,
                "帧预算=$budgetMs（须为正有限值）：无帧预算可对账",
                AccountantRejectReason.BUDGET_INVALID,
            )
        }
        if (samples.isEmpty()) {
            return insufficient(
                events,
                "阶段样本集为空：须上层先回传本帧各阶段实测耗时",
                AccountantRejectReason.EMPTY_STAGES,
            )
        }

        val seen = mutableSetOf<RenderStage>()
        for (sample in samples) {
            if (!seen.add(sample.stage)) {
                return insufficient(
                    events,
                    "阶段 ${sample.stage.title} 重复提交：阶段账冲突，须上层去重",
                    AccountantRejectReason.DUPLICATE_STAGE,
                )
            }
            if (!sample.allottedMs.isFinite() || sample.allottedMs < 0.0) {
                return insufficient(
                    events,
                    "阶段 ${sample.stage.title} 分配=${sample.allottedMs}ms（须为非负有限值）",
                    AccountantRejectReason.ALLOTTED_INVALID,
                )
            }
            if (!sample.elapsedMs.isFinite() || sample.elapsedMs < 0.0) {
                return insufficient(
                    events,
                    "阶段 ${sample.stage.title} 实测=${sample.elapsedMs}ms（须为非负有限值）",
                    AccountantRejectReason.ELAPSED_INVALID,
                )
            }
        }

        events += FrameAccountEvent.ValidityChecked(true, null)

        val records = samples
            .sortedBy { it.stage.order }
            .map { sample -> assessStage(sample, events) }

        val totalElapsed = records.sumOf { it.elapsedMs }
        val overrunStages = records.filter { it.verdict is StageVerdict.Overrun }
            .map { it.stage }
        val epsilon = RenderStageThresholds.ELAPSED_EPSILON

        val state = when {
            totalElapsed > budgetMs + epsilon -> FrameAccountState.FrameOverrun(
                records = records,
                overrunStages = overrunStages,
                totalElapsedMs = totalElapsed,
                totalBudgetMs = budgetMs,
                excessMs = totalElapsed - budgetMs,
            )

            overrunStages.isNotEmpty() -> FrameAccountState.StageOverrun(
                records = records,
                overrunStages = overrunStages,
                totalElapsedMs = totalElapsed,
                totalBudgetMs = budgetMs,
                headroomMs = budgetMs - totalElapsed,
            )

            else -> FrameAccountState.OnTrack(
                records = records,
                totalElapsedMs = totalElapsed,
                totalBudgetMs = budgetMs,
                headroomMs = budgetMs - totalElapsed,
            )
        }
        events += FrameAccountEvent.DecisionRecorded(state)
        return AccountantOutcome(state, events)
    }

    private fun assessStage(
        sample: StageSample,
        events: MutableList<FrameAccountEvent>,
    ): StageRecord {
        val verdict = when {
            sample.allottedMs == 0.0 -> StageVerdict.Skipped(sample.elapsedMs)
            sample.elapsedMs > sample.allottedMs + RenderStageThresholds.ELAPSED_EPSILON ->
                StageVerdict.Overrun(headroomMs = sample.allottedMs - sample.elapsedMs)

            else -> StageVerdict.Within(headroomMs = sample.allottedMs - sample.elapsedMs)
        }
        val record = StageRecord(sample.stage, sample.allottedMs, sample.elapsedMs, verdict)
        events += FrameAccountEvent.StageAssessed(record)
        return record
    }

    private fun insufficient(
        events: MutableList<FrameAccountEvent>,
        reason: String,
        code: AccountantRejectReason,
    ): AccountantOutcome {
        events += FrameAccountEvent.ValidityChecked(false, reason)
        val state = FrameAccountState.InsufficientData(reason, code)
        events += FrameAccountEvent.DecisionRecorded(state)
        return AccountantOutcome(state, events)
    }
}
