package io.legado.app.core.host.ruyistep

/**
 * 如意云头高宽配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：云头高、头宽 ≥0 合法，头宽必须 >0，负值落 Failed；云头高为零落 Empty；
 * 高宽比千分比 = 高 * 1000 / 头宽（整数商，除法前先判头宽为零，乘法走 Long 防溢出）；
 * 千分比 < 600 判过扁，落 Degraded；建议头数基准 = 头宽 / 24（保底 1），过扁时减半仍保底 1。
 * nowMs 仅入参透传，不取系统时钟。
 */
class RuyistepHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        headHeight = 0,
        headWidth = 0,
        ratioPerMille = 0,
        flat = false,
        suggestCount = 0,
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
    var stats: RuyistepStats = RuyistepStats.Empty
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
        if (e.headHeight < 0 || e.headWidth < 0 || e.headWidth == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "ruyistep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.headHeight == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.HEIGHT_ZERO
            lastHint = "ruyistep-height-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.HEIGHT_ZERO,
                messageKey = "ruyistep-height-zero",
                adviceKey = "ruyistep-advice-set-height",
                resolved = false,
                headHeight = 0,
                headWidth = e.headWidth,
                ratioPerMille = 0,
                flat = true,
                suggestCount = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val ratioPerMille = (e.headHeight.toLong() * 1000L / e.headWidth).toInt()
        val flat = ratioPerMille < FLAT_BOUND
        val baseline = e.headWidth / HEAD_UNIT
        val clampedBaseline = if (baseline < 1) 1 else baseline
        val suggestCount = if (flat) {
            val halved = clampedBaseline / 2
            if (halved < 1) 1 else halved
        } else {
            clampedBaseline
        }
        if (flat) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                flatCount = stats.flatCount + 1,
            )
            lastMark = StepMark.TOO_FLAT
            lastHint = "ruyistep-too-flat"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.TOO_FLAT,
                messageKey = "ruyistep-too-flat",
                adviceKey = "ruyistep-advice-raise-head",
                resolved = false,
                headHeight = e.headHeight,
                headWidth = e.headWidth,
                ratioPerMille = ratioPerMille,
                flat = true,
                suggestCount = suggestCount,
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
            messageKey = "ruyistep-ready",
            adviceKey = "ruyistep-advice-none",
            resolved = true,
            headHeight = e.headHeight,
            headWidth = e.headWidth,
            ratioPerMille = ratioPerMille,
            flat = false,
            suggestCount = suggestCount,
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
            headHeight = 0,
            headWidth = 0,
            ratioPerMille = 0,
            flat = false,
            suggestCount = 0,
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
        const val FLAT_BOUND = 600
        const val HEAD_UNIT = 24
    }
}
