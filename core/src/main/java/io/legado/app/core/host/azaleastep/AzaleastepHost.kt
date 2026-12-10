package io.legado.app.core.host.azaleastep

/**
 * 杜鹃纹花期分期状态机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：进度先过 NaN / 负 / 超 1 三道拒收；合法进度按 1/5 等分落期。
 * 边界等值归属写死归后一期：进度恰等于 i/5 时落入第 i 期（如 0.2 落初绽、0.8 落残）；
 * 1.0 固定落残期，0.0 固定落蕾期。nowMs 仅入参透传，不取系统时钟。
 */
class AzaleastepHost {

    /** 当前分期结论（不可变，外部只读）。 */
    var state: StepResolution = emptyResolution(nowMs = 0L)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AzaleastepStats = AzaleastepStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Analyze -> onAnalyze(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onAnalyze(e: StepEvent.Analyze): StepResolution {
        val progress = e.progress
        if (progress.isNaN()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1, nanCount = stats.nanCount + 1)
            lastMark = StepMark.PROGRESS_NAN
            lastHint = "azaleastep-progress-nan"
            reasonCode = CODE_NAN
            state = failedResolution(StepReason.PROGRESS_NAN, "azaleastep-progress-nan", CODE_NAN, progress, e.nowMs)
            stage = StepStage.Failed
            return state
        }
        if (progress < 0.0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.PROGRESS_BELOW
            lastHint = "azaleastep-progress-below"
            reasonCode = CODE_BELOW
            state = failedResolution(StepReason.PROGRESS_BELOW, "azaleastep-progress-below", CODE_BELOW, progress, e.nowMs)
            stage = StepStage.Failed
            return state
        }
        if (progress > 1.0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.PROGRESS_ABOVE
            lastHint = "azaleastep-progress-above"
            reasonCode = CODE_ABOVE
            state = failedResolution(StepReason.PROGRESS_ABOVE, "azaleastep-progress-above", CODE_ABOVE, progress, e.nowMs)
            stage = StepStage.Failed
            return state
        }
        val index = if (progress >= 1.0) {
            // 末期上界含 1.0；不特判会把 1.0 乘出 5，越出下标集合。
            PHASE_COUNT - 1
        } else {
            (progress * PHASE_COUNT).toInt()
        }
        val phase = FlowerPhase.of(index)
        val lower = index.toDouble() / PHASE_COUNT
        val upper = (index + 1).toDouble() / PHASE_COUNT
        stats = when (phase) {
            FlowerPhase.BUD -> stats.copy(readyCount = stats.readyCount + 1, budCount = stats.budCount + 1)
            FlowerPhase.EARLY -> stats.copy(readyCount = stats.readyCount + 1, earlyCount = stats.earlyCount + 1)
            FlowerPhase.HALF -> stats.copy(readyCount = stats.readyCount + 1, halfCount = stats.halfCount + 1)
            FlowerPhase.FULL -> stats.copy(readyCount = stats.readyCount + 1, fullCount = stats.fullCount + 1)
            FlowerPhase.WILT -> stats.copy(readyCount = stats.readyCount + 1, wiltCount = stats.wiltCount + 1)
        }
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = phase.labelKey,
            resolved = true,
            progress = progress,
            phaseIndex = index,
            phase = phase,
            lowerBound = lower,
            upperBound = upper,
            phaseCount = PHASE_COUNT,
            boundaryRule = BOUNDARY_RULE,
            errorCode = 0,
            nowMs = e.nowMs,
        )
        stage = StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = emptyResolution(nowMs = 0L)
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    private fun failedResolution(
        reason: StepReason,
        messageKey: String,
        code: Int,
        progress: Double,
        nowMs: Long,
    ): StepResolution = StepResolution(
        reason = reason,
        messageKey = messageKey,
        resolved = false,
        progress = progress,
        phaseIndex = -1,
        phase = FlowerPhase.WILT,
        lowerBound = 0.0,
        upperBound = 1.0,
        phaseCount = PHASE_COUNT,
        boundaryRule = BOUNDARY_RULE,
        errorCode = code,
        nowMs = nowMs,
    )

    private fun emptyResolution(nowMs: Long): StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        resolved = false,
        progress = 0.0,
        phaseIndex = -1,
        phase = FlowerPhase.BUD,
        lowerBound = 0.0,
        upperBound = 1.0,
        phaseCount = PHASE_COUNT,
        boundaryRule = BOUNDARY_RULE,
        errorCode = 0,
        nowMs = nowMs,
    )

    companion object {
        const val PHASE_COUNT = 5
        const val CODE_NAN = 1
        const val CODE_BELOW = 2
        const val CODE_ABOVE = 3
        const val CODE_INVALID = 4

        /** 边界归属规则键：等值归后一期，供壳层与观测打点对照。 */
        const val BOUNDARY_RULE = "equal_to_later"
    }
}
