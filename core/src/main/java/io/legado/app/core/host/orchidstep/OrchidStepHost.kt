package io.legado.app.core.host.orchidstep

/**
 * 兰叶弯度出框测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：叶长、本宽 ≥0 合法，弯度须落在 0–90 度，越界落 Failed；
 * 叶长为 0 或本宽为 0 落 Empty；叶尖偏移 = 叶长 × 弯度 / 90（整数商）；
 * 本宽之半 = 本宽 / 2；偏移严格大于半宽判出框并落 Degraded；
 * 出框时建议弯度 = 半宽 × 90 / 叶长，夹到 0–90；合规时回写原弯度。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class OrchidStepHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: StepResult = StepResult(
        leafLength = 0,
        bendDeg = 0,
        pageWidth = 0,
        tipOffset = 0,
        outOfFrame = false,
        advisedBend = 0,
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
    var stats: OrchidStepStats = OrchidStepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Measure -> onMeasure(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(e: StepEvent.Measure): StepResult {
        if (e.leafLength < 0 || e.pageWidth < 0 || e.bendDeg < 0 || e.bendDeg > MAX_BEND) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "orchidstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.leafLength == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.LENGTH_ZERO
            lastHint = "orchidstep-length-zero"
            reasonCode = 0
            state = StepResult(
                leafLength = 0,
                bendDeg = e.bendDeg,
                pageWidth = e.pageWidth,
                tipOffset = 0,
                outOfFrame = false,
                advisedBend = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.pageWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.WIDTH_ZERO
            lastHint = "orchidstep-width-zero"
            reasonCode = 0
            state = StepResult(
                leafLength = e.leafLength,
                bendDeg = e.bendDeg,
                pageWidth = 0,
                tipOffset = 0,
                outOfFrame = false,
                advisedBend = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val tipOffset = e.leafLength * e.bendDeg / BEND_FULL
        val halfWidth = e.pageWidth / HALF
        val outOfFrame = tipOffset > halfWidth
        val rawAdvised = halfWidth * BEND_FULL / e.leafLength
        val advisedBend = when {
            rawAdvised < 0 -> 0
            rawAdvised > MAX_BEND -> MAX_BEND
            else -> rawAdvised
        }
        state = StepResult(
            leafLength = e.leafLength,
            bendDeg = e.bendDeg,
            pageWidth = e.pageWidth,
            tipOffset = tipOffset,
            outOfFrame = outOfFrame,
            advisedBend = if (outOfFrame) advisedBend else e.bendDeg,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            breachCount = stats.breachCount + if (outOfFrame) 1 else 0,
            lengthTotal = stats.lengthTotal + e.leafLength,
            bendTotal = stats.bendTotal + e.bendDeg,
            widthTotal = stats.widthTotal + e.pageWidth,
        )
        lastMark = if (outOfFrame) StepMark.BREACH else StepMark.READY
        lastHint = if (outOfFrame) "orchidstep-out-of-frame" else ""
        refreshStage(outOfFrame)
        return state
    }

    private fun onReset(): StepResult {
        state = StepResult(
            leafLength = 0,
            bendDeg = 0,
            pageWidth = 0,
            tipOffset = 0,
            outOfFrame = false,
            advisedBend = 0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(breach: Boolean) {
        if (stage == StepStage.Failed) return
        stage = when {
            !configured -> StepStage.Empty
            breach -> StepStage.Degraded
            else -> StepStage.Ready
        }
    }

    companion object {
        /** 满弯度：偏移按 90 度折算。 */
        const val BEND_FULL = 90

        /** 弯度上界：超过 90 度判非法。 */
        const val MAX_BEND = 90

        /** 半宽系数：本宽之半。 */
        const val HALF = 2

        const val CODE_INVALID_INPUT = 1
    }
}
