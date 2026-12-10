package io.legado.app.core.host.goosestep

/**
 * 雁阵纹压印·相邻雁距主机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：
 * 1. 雁距、雁宽任一为负先落 Failed；雁宽为零落 Empty（无笔画参照）；雁距为零落 Empty（无间距参照）。
 * 2. 重叠判据：雁距严格小于雁宽；余量 = 雁距 - 雁宽，负值即重叠。
 * 3. 建议雁距：重叠时取雁宽（相邻恰好相切，不再叠压），否则沿用原雁距。
 * 4. 纯 JVM，无平台依赖与协程；nowMs 仅入参透传；包间互不 import。
 */
class GoosestepHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: StepResult = StepResult(
        gooseGap = 0,
        gooseWidth = 0,
        overlapped = false,
        suggestedGap = 0,
        clearance = 0,
    )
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
    var stats: GoosestepStats = GoosestepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；重叠判定只在本宿主管，壳层不直改测算结果。 */
    fun dispatch(event: StepEvent): StepResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Step -> onStep(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onStep(e: StepEvent.Step): StepResult {
        if (e.gooseGap < 0 || e.gooseWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "goosestep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.gooseWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.WIDTH_ZERO
            lastHint = "goosestep-width-zero"
            reasonCode = 0
            state = StepResult(
                gooseGap = e.gooseGap,
                gooseWidth = 0,
                overlapped = false,
                suggestedGap = 0,
                clearance = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.gooseGap == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.GAP_ZERO
            lastHint = "goosestep-gap-zero"
            reasonCode = 0
            state = StepResult(
                gooseGap = 0,
                gooseWidth = e.gooseWidth,
                overlapped = false,
                suggestedGap = 0,
                clearance = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }

        val overlapped = e.gooseGap < e.gooseWidth
        val clearance = e.gooseGap - e.gooseWidth
        val suggestedGap = if (overlapped) e.gooseWidth else e.gooseGap

        state = StepResult(
            gooseGap = e.gooseGap,
            gooseWidth = e.gooseWidth,
            overlapped = overlapped,
            suggestedGap = suggestedGap,
            clearance = clearance,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            overlapCount = stats.overlapCount + if (overlapped) 1 else 0,
            gapTotal = stats.gapTotal + e.gooseGap,
            widthTotal = stats.widthTotal + e.gooseWidth,
        )
        lastMark = if (overlapped) StepMark.OVERLAP else StepMark.READY
        lastHint = if (overlapped) "goosestep-overlap" else ""
        refreshStage(overlapped)
        return state
    }

    private fun onReset(): StepResult {
        state = StepResult(
            gooseGap = 0,
            gooseWidth = 0,
            overlapped = false,
            suggestedGap = 0,
            clearance = 0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(overlap: Boolean) {
        if (stage == StepStage.Failed) return
        stage = when {
            !configured -> StepStage.Empty
            overlap -> StepStage.Degraded
            else -> StepStage.Ready
        }
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
    }
}
