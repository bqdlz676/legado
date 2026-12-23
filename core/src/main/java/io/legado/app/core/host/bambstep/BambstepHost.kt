package io.legado.app.core.host.bambstep

/**
 * 竹节纹节径配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：节距、节径 ≥0 合法，节距必须 >0，负值落 Failed；节径为零落 Empty；
 * 每节长 = 节距；节径比千分比 = 节径 * 1000 / 节距（整数商，除法前先判节距为零）；
 * 千分比 <300 判过细，落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class BambstepHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        pitch = 0,
        nodeDiameter = 0,
        segmentLength = 0,
        ratioPerMille = 0,
        thin = false,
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
    var stats: BambstepStats = BambstepStats.Empty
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
        if (e.pitch < 0 || e.nodeDiameter < 0 || e.pitch == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "bambstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.nodeDiameter == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.DIAMETER_ZERO
            lastHint = "bambstep-diameter-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.DIAMETER_ZERO,
                messageKey = "bambstep-diameter-zero",
                adviceKey = "bambstep-advice-set-diameter",
                resolved = false,
                pitch = e.pitch,
                nodeDiameter = 0,
                segmentLength = e.pitch,
                ratioPerMille = 0,
                thin = true,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val segmentLength = e.pitch
        val ratioPerMille = (e.nodeDiameter.toLong() * 1000L / e.pitch).toInt()
        val thin = ratioPerMille < RATIO_THIN_BOUND
        if (thin) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                thinCount = stats.thinCount + 1,
            )
            lastMark = StepMark.TOO_THIN
            lastHint = "bambstep-too-thin"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.TOO_THIN,
                messageKey = "bambstep-too-thin",
                adviceKey = "bambstep-advice-thicken",
                resolved = false,
                pitch = e.pitch,
                nodeDiameter = e.nodeDiameter,
                segmentLength = segmentLength,
                ratioPerMille = ratioPerMille,
                thin = true,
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
            messageKey = "bambstep-ready",
            adviceKey = "bambstep-advice-none",
            resolved = true,
            pitch = e.pitch,
            nodeDiameter = e.nodeDiameter,
            segmentLength = segmentLength,
            ratioPerMille = ratioPerMille,
            thin = false,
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
            pitch = 0,
            nodeDiameter = 0,
            segmentLength = 0,
            ratioPerMille = 0,
            thin = false,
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
        const val RATIO_THIN_BOUND = 300
    }
}
