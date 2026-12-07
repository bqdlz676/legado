package io.legado.app.core.host.plumstem

/**
 * 梅纹压印·枝段转折状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：枝段数、枝长、各转折角 ≥0 合法，负值落 Failed；段数为零落 Empty；
 * 总折角 = 各段角度之和（Long 累加）；每段长 = 枝长 / 枝段数，余量 = 枝长 % 枝段数；
 * 总折角 >6 判过折。除法前先判段数为零；nowMs 仅入参透传。
 */
class PlumstemHost {

    /** 当前转折结论（不可变，外部只读）。 */
    var state: StemResolution = StemResolution(
        reason = StemReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        segmentCount = 0,
        branchLength = 0,
        totalAngle = 0L,
        segmentLength = 0,
        segmentRemainder = 0,
        overFold = false,
        advisedAngle = ANGLE_MAX,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StemStage = StemStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StemMark = StemMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PlumstemStats = PlumstemStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StemEvent): StemResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StemEvent.Inspect -> onInspect(event)
            StemEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StemEvent.Inspect): StemResolution {
        val hasNegativeAngle = e.angles.any { it < 0 }
        if (e.segmentCount < 0 || e.branchLength < 0 || hasNegativeAngle) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StemMark.INVALID
            lastHint = "plumstem-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StemStage.Failed
            return state
        }
        if (e.segmentCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StemMark.NO_SEGMENT
            lastHint = "plumstem-no-segment"
            reasonCode = 0
            state = StemResolution(
                reason = StemReason.NO_SEGMENT,
                messageKey = "plumstem-no-segment",
                adviceKey = "plumstem-advice-add-segment",
                resolved = false,
                segmentCount = 0,
                branchLength = e.branchLength,
                totalAngle = e.angles.sumOf { it.toLong() },
                segmentLength = 0,
                segmentRemainder = 0,
                overFold = false,
                advisedAngle = ANGLE_MAX,
            )
            configured = true
            stage = StemStage.Empty
            return state
        }
        val totalAngle = e.angles.sumOf { it.toLong() }
        val segmentLength = e.branchLength / e.segmentCount
        val segmentRemainder = e.branchLength % e.segmentCount
        val overFold = totalAngle > ANGLE_MAX
        if (overFold) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                overFoldCount = stats.overFoldCount + 1,
            )
            lastMark = StemMark.OVER_FOLD
            lastHint = "plumstem-over-fold"
            reasonCode = 0
            state = StemResolution(
                reason = StemReason.OVER_FOLD,
                messageKey = "plumstem-over-fold",
                adviceKey = "plumstem-advice-flatten-angle",
                resolved = false,
                segmentCount = e.segmentCount,
                branchLength = e.branchLength,
                totalAngle = totalAngle,
                segmentLength = segmentLength,
                segmentRemainder = segmentRemainder,
                overFold = true,
                advisedAngle = ANGLE_MAX,
            )
            configured = true
            stage = StemStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StemMark.READY
        lastHint = ""
        reasonCode = 0
        state = StemResolution(
            reason = StemReason.READY,
            messageKey = "plumstem-ready",
            adviceKey = "plumstem-advice-none",
            resolved = true,
            segmentCount = e.segmentCount,
            branchLength = e.branchLength,
            totalAngle = totalAngle,
            segmentLength = segmentLength,
            segmentRemainder = segmentRemainder,
            overFold = false,
            advisedAngle = ANGLE_MAX,
        )
        configured = true
        stage = StemStage.Ready
        return state
    }

    private fun onReset(): StemResolution {
        state = StemResolution(
            reason = StemReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            segmentCount = 0,
            branchLength = 0,
            totalAngle = 0L,
            segmentLength = 0,
            segmentRemainder = 0,
            overFold = false,
            advisedAngle = ANGLE_MAX,
        )
        configured = false
        stage = StemStage.Empty
        reasonCode = 0
        lastMark = StemMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val ANGLE_MAX = 6
    }
}
