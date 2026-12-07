package io.legado.app.core.host.transblankz

/**
 * 翻译空态宿主（纯 JVM，无渲染、无 IO、无系统时钟、无协程）。
 *
 * 归类口径（优先级从高到低）：
 * - 原文为空：给原文空态文案键与建议。
 * - 引擎全部失败：给引擎全失败文案键与建议。
 * - 译文为空：给译文空态文案键与建议。
 * - 其余情况为 NONE，进 Ready；部分引擎失败但仍出译文进 Degraded；
 *   时间戳为负、引擎总数为负或失败清单超出总数直接进 Failed 态，报告归零位。
 */
class TransblankzHost {

    private val recorder = TransblankzStatsRecorder()

    private var initialized = false
    private var last: BlankOutcome = emptyOutcome()

    /** 投递一个判定事件，返回迁移回执。 */
    fun accept(event: BlankEvent): BlankOutcome = when (event) {
        is BlankEvent.Inspect -> inspect(event.source, event.target, event.failedEngines, event.totalEngines, event.nowMs)
        is BlankEvent.Reset -> onReset()
    }

    /**
     * 按翻译现场判定空态；非法输入返回 INVALID 回执，报告归零。
     */
    fun inspect(
        source: String,
        target: String,
        failedEngines: List<String>,
        totalEngines: Int,
        nowMs: Long,
    ): BlankOutcome {
        recorder.recordInspect()
        val invalidReason = validate(failedEngines.size, totalEngines, nowMs)
        if (invalidReason.isNotEmpty()) {
            recorder.recordInvalid()
            initialized = true
            last = BlankOutcome(emptyReport(), BlankMark.INVALID, invalidReason)
            return last
        }
        val sourceBlank = source.isBlank()
        val targetBlank = target.isBlank()
        val engineAllFailed = totalEngines > 0 && failedEngines.size == totalEngines
        val kind: BlankKind
        val mark: BlankMark
        val copyKey: String
        val suggestion: String
        when {
            sourceBlank -> {
                kind = BlankKind.SOURCE_EMPTY
                mark = BlankMark.SOURCE
                copyKey = KEY_SOURCE
                suggestion = SUGGEST_SOURCE
                recorder.recordSourceBlank()
            }
            engineAllFailed -> {
                kind = BlankKind.ENGINE_ALL_FAILED
                mark = BlankMark.ENGINE
                copyKey = KEY_ENGINE
                suggestion = SUGGEST_ENGINE
                recorder.recordEngineFailed()
            }
            targetBlank -> {
                kind = BlankKind.TARGET_EMPTY
                mark = BlankMark.TARGET
                copyKey = KEY_TARGET
                suggestion = SUGGEST_TARGET
                recorder.recordTargetBlank()
            }
            else -> {
                kind = BlankKind.NONE
                mark = BlankMark.OK
                copyKey = ""
                suggestion = ""
            }
        }
        val partialFailure = totalEngines > 0 && failedEngines.size in 1 until totalEngines
        if (kind == BlankKind.NONE && partialFailure) {
            recorder.recordDegraded()
        } else if (kind == BlankKind.NONE) {
            recorder.recordReady()
        }
        val report = BlankReport(
            kind = kind,
            copyKey = copyKey,
            suggestion = suggestion,
            sourceChars = source.trim().length,
            targetChars = target.trim().length,
            failedEngines = failedEngines.size,
            totalEngines = totalEngines,
            nowMs = nowMs,
        )
        initialized = true
        last = BlankOutcome(report = report, mark = mark, reason = "")
        return last
    }

    /** 当前空态只读回执。 */
    fun state(): BlankOutcome = last

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = when {
        !initialized -> BlankStage.Empty
        last.mark == BlankMark.INVALID -> BlankStage.Failed
        last.report.kind == BlankKind.NONE && partialFailure() -> BlankStage.Degraded
        last.report.kind == BlankKind.NONE -> BlankStage.Ready
        else -> BlankStage.Empty
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TransblankzStats = recorder.snapshot()

    private fun partialFailure(): Boolean {
        val failed = last.report.failedEngines
        val total = last.report.totalEngines
        return total > 0 && failed in 1 until total
    }

    private fun onReset(): BlankOutcome {
        initialized = false
        last = emptyOutcome()
        return last
    }

    private fun validate(failedCount: Int, totalEngines: Int, nowMs: Long): String {
        if (nowMs < 0) return "nowMs negative"
        if (totalEngines < 0) return "total engines negative"
        if (failedCount > totalEngines) return "failed engines exceed total"
        return ""
    }

    private fun emptyReport(): BlankReport = BlankReport(
        kind = BlankKind.NONE,
        copyKey = "",
        suggestion = "",
        sourceChars = 0,
        targetChars = 0,
        failedEngines = 0,
        totalEngines = 0,
        nowMs = 0L,
    )

    private fun emptyOutcome(): BlankOutcome = BlankOutcome(
        report = emptyReport(),
        mark = BlankMark.OK,
        reason = "",
    )

    private companion object {

        /** 原文空态文案键。 */
        const val KEY_SOURCE = "translate.blank.source"

        /** 译文空态文案键。 */
        const val KEY_TARGET = "translate.blank.target"

        /** 引擎全失败文案键。 */
        const val KEY_ENGINE = "translate.blank.engine"

        /** 原文空态建议。 */
        const val SUGGEST_SOURCE = "请先选中需要翻译的原文段落"

        /** 译文空态建议。 */
        const val SUGGEST_TARGET = "译文尚未返回，可稍后重试或切换引擎"

        /** 引擎全失败建议。 */
        const val SUGGEST_ENGINE = "翻译引擎暂不可用，请检查网络后重试"
    }
}
