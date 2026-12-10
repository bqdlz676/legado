package io.legado.app.core.host.cranestep

/**
 * 鹤姿立颈测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：立姿高、颈长 ≥0 合法，负值落 Failed；立姿高为 0 或颈长为 0 落 Empty；
 * 颈占高比 = 颈长 × 1000 / 立姿高（千分比整数商，除法前先判立姿高非零）；
 * 千分比严格低于下限 200 判颈短并落 Degraded；建议颈长取维持 200‰ 所需的最小值
 * （立姿高 / 5 向上取整），合规时回写原颈长。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class CraneStepHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: CraneStepResult = CraneStepResult(
        stanceHeight = 0,
        neckLength = 0,
        neckRatioPerMille = 0,
        tooShort = false,
        advisedNeck = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: CraneStepStage = CraneStepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CraneStepMark = CraneStepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CraneStepStats = CraneStepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: CraneStepEvent): CraneStepResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CraneStepEvent.Measure -> onMeasure(event)
            CraneStepEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(e: CraneStepEvent.Measure): CraneStepResult {
        if (e.stanceHeight < 0 || e.neckLength < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CraneStepMark.INVALID
            lastHint = "cranestep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = CraneStepStage.Failed
            return state
        }
        if (e.stanceHeight == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CraneStepMark.HEIGHT_ZERO
            lastHint = "cranestep-height-zero"
            reasonCode = 0
            state = CraneStepResult(
                stanceHeight = 0,
                neckLength = e.neckLength,
                neckRatioPerMille = 0,
                tooShort = false,
                advisedNeck = 0,
            )
            configured = true
            stage = CraneStepStage.Empty
            return state
        }
        if (e.neckLength == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CraneStepMark.NECK_ZERO
            lastHint = "cranestep-neck-zero"
            reasonCode = 0
            state = CraneStepResult(
                stanceHeight = e.stanceHeight,
                neckLength = 0,
                neckRatioPerMille = 0,
                tooShort = false,
                advisedNeck = 0,
            )
            configured = true
            stage = CraneStepStage.Empty
            return state
        }
        val ratio = (e.neckLength.toLong() * PER_MILLE / e.stanceHeight).toInt()
        val tooShort = ratio < SHORT_BOUND
        val advisedNeck = if (tooShort) (e.stanceHeight + 4) / 5 else e.neckLength
        state = CraneStepResult(
            stanceHeight = e.stanceHeight,
            neckLength = e.neckLength,
            neckRatioPerMille = ratio,
            tooShort = tooShort,
            advisedNeck = advisedNeck,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            shortCount = stats.shortCount + if (tooShort) 1 else 0,
            heightTotal = stats.heightTotal + e.stanceHeight,
            neckTotal = stats.neckTotal + e.neckLength,
        )
        lastMark = if (tooShort) CraneStepMark.SHORT else CraneStepMark.READY
        lastHint = if (tooShort) "cranestep-neck-short" else ""
        refreshStage(tooShort)
        return state
    }

    private fun onReset(): CraneStepResult {
        state = CraneStepResult(
            stanceHeight = 0,
            neckLength = 0,
            neckRatioPerMille = 0,
            tooShort = false,
            advisedNeck = 0,
        )
        configured = false
        stage = CraneStepStage.Empty
        reasonCode = 0
        lastMark = CraneStepMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(short: Boolean) {
        if (stage == CraneStepStage.Failed) return
        stage = when {
            !configured -> CraneStepStage.Empty
            short -> CraneStepStage.Degraded
            else -> CraneStepStage.Ready
        }
    }

    companion object {
        /** 颈短下限：颈占高千分比低于该值即判颈短。 */
        const val SHORT_BOUND = 200

        /** 千分比换算系数。 */
        const val PER_MILLE = 1000

        const val CODE_INVALID_INPUT = 1
    }
}
