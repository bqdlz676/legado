package io.legado.app.core.host.curlstep

/**
 * 螭龙卷身卷距配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：递减量、线宽 ≥0 合法，负值落 Failed；递减量为零落 Empty，线宽为零落 Empty；
 * 净余间隙 = 递减量 - 线宽；粘连判定：递减量 ≤ 线宽（即隙不宽于线宽），落 Degraded；
 * 建议递降：粘连时抬到线宽 + 安全余量，未粘连回显原递减量；其余落 Ready。
 * 本包不做除法，不涉除零；nowMs 仅入参透传，不取系统时钟。
 */
class CurlstepHost {

    /** 当前卷距结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        diameterDrop = 0,
        lineWidth = 0,
        gap = 0,
        stuck = false,
        suggestedDrop = 0,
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
    var stats: CurlstepStats = CurlstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        if (e.diameterDrop < 0 || e.lineWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "curlstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.diameterDrop == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.DROP_ZERO
            lastHint = "curlstep-drop-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.DROP_ZERO,
                messageKey = "curlstep-drop-zero",
                adviceKey = "curlstep-advice-set-drop",
                resolved = false,
                diameterDrop = 0,
                lineWidth = e.lineWidth,
                gap = -e.lineWidth,
                stuck = true,
                suggestedDrop = e.lineWidth + STEP_SAFETY,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.lineWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.WIDTH_ZERO
            lastHint = "curlstep-width-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.WIDTH_ZERO,
                messageKey = "curlstep-width-zero",
                adviceKey = "curlstep-advice-set-width",
                resolved = false,
                diameterDrop = e.diameterDrop,
                lineWidth = 0,
                gap = e.diameterDrop,
                stuck = false,
                suggestedDrop = e.diameterDrop,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val gap = e.diameterDrop - e.lineWidth
        val stuck = e.diameterDrop <= e.lineWidth
        val suggestedDrop = if (stuck) e.lineWidth + STEP_SAFETY else e.diameterDrop
        if (stuck) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                stuckCount = stats.stuckCount + 1,
            )
            lastMark = StepMark.STUCK
            lastHint = "curlstep-stuck"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.STUCK,
                messageKey = "curlstep-stuck",
                adviceKey = "curlstep-advice-widen-drop",
                resolved = false,
                diameterDrop = e.diameterDrop,
                lineWidth = e.lineWidth,
                gap = gap,
                stuck = true,
                suggestedDrop = suggestedDrop,
            )
            configured = true
            stage = StepStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "curlstep-ready",
            adviceKey = "curlstep-advice-none",
            resolved = true,
            diameterDrop = e.diameterDrop,
            lineWidth = e.lineWidth,
            gap = gap,
            stuck = false,
            suggestedDrop = suggestedDrop,
        )
        configured = true
        stage = StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            diameterDrop = 0,
            lineWidth = 0,
            gap = 0,
            stuck = false,
            suggestedDrop = 0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val STEP_SAFETY = 2
    }
}
