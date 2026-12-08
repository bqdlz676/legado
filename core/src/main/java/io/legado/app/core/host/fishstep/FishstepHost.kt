package io.legado.app.core.host.fishstep

/**
 * 鱼纹压印·尾摆幅度状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：身长必须 >0，摆角在 0..360 之间，越界落 Failed；摆角为零落 Empty；
 * 鱼宽 = 身长 / 4；半框 = 鱼宽 / 2；偏移 = 身长 * 角度 / 180（Long 中间量防溢出）；
 * 偏移 > 半框判出框落 Degraded；建议角 = 半框 * 180 / 身长。除法前先判零；nowMs 仅入参透传。
 */
class FishstepHost {

    /** 当前摆尾结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        bodyLength = 0,
        tailAngle = 0,
        fishWidth = 0,
        halfFrame = 0,
        tailOffset = 0,
        outOfFrame = false,
        advisedAngle = 0,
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
    var stats: FishstepStats = FishstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先累计 eventTotal，再按 Sway 估算或 Reset 复位；
     *  计数与分流在同一处收口，避免漏计事件或把复位误当成一次摆尾结论。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Sway -> onSway(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onSway(e: StepEvent.Sway): StepResolution {
        if (e.bodyLength < 0 || e.bodyLength == 0 || e.tailAngle < 0 || e.tailAngle > DEG_FULL) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "fishstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        val fishWidth = e.bodyLength / WIDTH_DIV
        val halfFrame = fishWidth / 2
        val advisedAngle = if (e.bodyLength > 0) halfFrame * HALF_TURN / e.bodyLength else 0
        if (e.tailAngle == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.NO_SWING
            lastHint = "fishstep-no-swing"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.NO_SWING,
                messageKey = "fishstep-no-swing",
                adviceKey = "fishstep-advice-set-angle",
                resolved = false,
                bodyLength = e.bodyLength,
                tailAngle = 0,
                fishWidth = fishWidth,
                halfFrame = halfFrame,
                tailOffset = 0,
                outOfFrame = false,
                advisedAngle = advisedAngle,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val tailOffset = (e.bodyLength.toLong() * e.tailAngle / HALF_TURN).toInt()
        val outOfFrame = tailOffset > halfFrame
        if (outOfFrame) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                outCount = stats.outCount + 1,
            )
            lastMark = StepMark.OUT_OF_FRAME
            lastHint = "fishstep-out-of-frame"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.OUT_OF_FRAME,
                messageKey = "fishstep-out-of-frame",
                adviceKey = "fishstep-advice-lower-angle",
                resolved = false,
                bodyLength = e.bodyLength,
                tailAngle = e.tailAngle,
                fishWidth = fishWidth,
                halfFrame = halfFrame,
                tailOffset = tailOffset,
                outOfFrame = true,
                advisedAngle = advisedAngle,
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
            messageKey = "fishstep-ready",
            adviceKey = "fishstep-advice-none",
            resolved = true,
            bodyLength = e.bodyLength,
            tailAngle = e.tailAngle,
            fishWidth = fishWidth,
            halfFrame = halfFrame,
            tailOffset = tailOffset,
            outOfFrame = false,
            advisedAngle = advisedAngle,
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
            bodyLength = 0,
            tailAngle = 0,
            fishWidth = 0,
            halfFrame = 0,
            tailOffset = 0,
            outOfFrame = false,
            advisedAngle = 0,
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
        const val DEG_FULL = 360
        const val HALF_TURN = 180
        const val WIDTH_DIV = 4
    }
}
