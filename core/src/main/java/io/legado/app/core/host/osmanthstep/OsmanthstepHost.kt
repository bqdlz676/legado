package io.legado.app.core.host.osmanthstep

/**
 * 桂花纹枝节排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：枝数、枝长 ≥0 合法，枝数必须 >0，负值落 Failed；枝长为零落 Empty；
 * 节距 = 枝长 / 枝数（整数商），末枝余长 = 枝长 % 枝数，除法前先判枝数为零；
 * 节距 < 基准粒径判需减枝，落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class OsmanthstepHost {

    /** 当前枝节结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        branchCount = 0,
        branchLength = 0,
        nodePitch = 0,
        tailRemainder = 0,
        reduceBranches = false,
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
    var stats: OsmanthstepStats = OsmanthstepStats.Empty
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
        if (e.branchCount < 0 || e.branchLength < 0 || e.branchCount == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "osmanthstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.branchLength == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.LENGTH_ZERO
            lastHint = "osmanthstep-length-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.LENGTH_ZERO,
                messageKey = "osmanthstep-length-zero",
                adviceKey = "osmanthstep-advice-set-length",
                resolved = false,
                branchCount = e.branchCount,
                branchLength = 0,
                nodePitch = 0,
                tailRemainder = 0,
                reduceBranches = false,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val nodePitch = e.branchLength / e.branchCount
        val tailRemainder = e.branchLength % e.branchCount
        val reduceBranches = nodePitch < NOMINAL_GRAIN
        if (reduceBranches) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                crowdedCount = stats.crowdedCount + 1,
            )
            lastMark = StepMark.CROWDED
            lastHint = "osmanthstep-reduce-branches"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.CROWDED,
                messageKey = "osmanthstep-reduce-branches",
                adviceKey = "osmanthstep-advice-cut-branch",
                resolved = false,
                branchCount = e.branchCount,
                branchLength = e.branchLength,
                nodePitch = nodePitch,
                tailRemainder = tailRemainder,
                reduceBranches = true,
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
            messageKey = "osmanthstep-ready",
            adviceKey = "osmanthstep-advice-none",
            resolved = true,
            branchCount = e.branchCount,
            branchLength = e.branchLength,
            nodePitch = nodePitch,
            tailRemainder = tailRemainder,
            reduceBranches = false,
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
            branchCount = 0,
            branchLength = 0,
            nodePitch = 0,
            tailRemainder = 0,
            reduceBranches = false,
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
        const val NOMINAL_GRAIN = 4
    }
}
