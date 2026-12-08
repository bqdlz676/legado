package io.legado.app.core.host.butterstep

/**
 * 翅脉间距测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：脉数、翼宽 ≥0 合法，负值落 Failed；脉数为 0 或翼宽为 0 落 Empty；
 * 每脉间距 = 翼宽 / 脉数（整数商，除法前先判脉数非零）；间距严格小于 3 判过密并落 Degraded；
 * 过密时建议脉数 = 翼宽 / 目标间距 3，下限 1；合规时回写原脉数。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class ButterstepHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: StepResult = StepResult(
        veinCount = 0,
        wingWidth = 0,
        spacing = 0,
        tooDense = false,
        advisedVeins = 0,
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
    var stats: ButterstepStats = ButterstepStats.Empty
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
        if (e.veinCount < 0 || e.wingWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "butterstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.veinCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.VEIN_ZERO
            lastHint = "butterstep-vein-zero"
            reasonCode = 0
            state = StepResult(
                veinCount = 0,
                wingWidth = e.wingWidth,
                spacing = 0,
                tooDense = false,
                advisedVeins = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.wingWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.WIDTH_ZERO
            lastHint = "butterstep-width-zero"
            reasonCode = 0
            state = StepResult(
                veinCount = e.veinCount,
                wingWidth = 0,
                spacing = 0,
                tooDense = false,
                advisedVeins = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val spacing = e.wingWidth / e.veinCount
        val tooDense = spacing < DENSE_BELOW
        val rawAdvised = e.wingWidth / TARGET_SPACING
        val advisedVeins = if (tooDense) {
            if (rawAdvised < ADVISED_FLOOR) ADVISED_FLOOR else rawAdvised
        } else {
            e.veinCount
        }
        state = StepResult(
            veinCount = e.veinCount,
            wingWidth = e.wingWidth,
            spacing = spacing,
            tooDense = tooDense,
            advisedVeins = advisedVeins,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            denseCount = stats.denseCount + if (tooDense) 1 else 0,
            veinTotal = stats.veinTotal + e.veinCount,
            widthTotal = stats.widthTotal + e.wingWidth,
        )
        lastMark = if (tooDense) StepMark.DENSE else StepMark.READY
        lastHint = if (tooDense) "butterstep-too-dense" else ""
        refreshStage(tooDense)
        return state
    }

    private fun onReset(): StepResult {
        state = StepResult(
            veinCount = 0,
            wingWidth = 0,
            spacing = 0,
            tooDense = false,
            advisedVeins = 0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(dense: Boolean) {
        if (stage == StepStage.Failed) return
        stage = when {
            !configured -> StepStage.Empty
            dense -> StepStage.Degraded
            else -> StepStage.Ready
        }
    }

    companion object {
        /** 过密阈值：间距严格小于 3 判过密。 */
        const val DENSE_BELOW = 3

        /** 目标间距：过密时按每脉 3 回推建议脉数。 */
        const val TARGET_SPACING = 3

        /** 建议脉数下限：翼宽很薄时也至少保留一脉。 */
        const val ADVISED_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
