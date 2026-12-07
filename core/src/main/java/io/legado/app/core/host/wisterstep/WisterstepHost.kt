package io.legado.app.core.host.wisterstep

/**
 * 紫藤纹压印·串列间距状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：串数、本宽 ≥0 合法，负值落 Failed；串数为零落 Empty（CLUSTER_ZERO）；本宽为零落 Empty（WIDTH_ZERO）；
 * 间距 = 本宽 / 串数（串数已先判零，除数安全）；末串余宽 = 本宽 − 串数 × 间距，不足截到 0；
 * 需减串 = 间距严格小于 [SPACING_BOUND]，落 Degraded；建议串数 = 本宽 / [SPACING_BOUND]，下限 1。
 * nowMs 仅入参透传；包间互不 import。
 */
class WisterstepHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        clusterCount = 0,
        frameWidth = 0,
        spacing = 0,
        remainder = 0,
        needReduce = false,
        advisedCount = 0,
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
    var stats: WisterstepStats = WisterstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Adjust -> onAdjust(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onAdjust(e: StepEvent.Adjust): StepResolution {
        if (e.clusterCount < 0 || e.frameWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "wisterstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.clusterCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.CLUSTER_ZERO
            lastHint = "wisterstep-cluster-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.CLUSTER_ZERO,
                messageKey = "wisterstep-cluster-zero",
                adviceKey = "wisterstep-advice-set-clusters",
                resolved = false,
                clusterCount = 0,
                frameWidth = e.frameWidth,
                spacing = 0,
                remainder = 0,
                needReduce = false,
                advisedCount = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.frameWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.WIDTH_ZERO
            lastHint = "wisterstep-width-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.WIDTH_ZERO,
                messageKey = "wisterstep-width-zero",
                adviceKey = "wisterstep-advice-set-width",
                resolved = false,
                clusterCount = e.clusterCount,
                frameWidth = 0,
                spacing = 0,
                remainder = 0,
                needReduce = false,
                advisedCount = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val spacing = e.frameWidth / e.clusterCount
        val occupied = e.clusterCount * spacing
        val remainder = if (e.frameWidth > occupied) e.frameWidth - occupied else 0
        val needReduce = spacing < SPACING_BOUND
        val advisedRaw = e.frameWidth / SPACING_BOUND
        val advisedCount = if (advisedRaw < ADVISED_FLOOR) ADVISED_FLOOR else advisedRaw
        state = StepResolution(
            reason = if (needReduce) StepReason.REDUCE else StepReason.READY,
            messageKey = if (needReduce) "wisterstep-need-reduce" else "wisterstep-ready",
            adviceKey = if (needReduce) "wisterstep-advice-cut-clusters" else "wisterstep-advice-none",
            resolved = !needReduce,
            clusterCount = e.clusterCount,
            frameWidth = e.frameWidth,
            spacing = spacing,
            remainder = remainder,
            needReduce = needReduce,
            advisedCount = advisedCount,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            reduceCount = stats.reduceCount + if (needReduce) 1 else 0,
            clusterTotal = stats.clusterTotal + e.clusterCount,
            widthTotal = stats.widthTotal + e.frameWidth,
            spacingTotal = stats.spacingTotal + spacing,
        )
        lastMark = if (needReduce) StepMark.REDUCE else StepMark.READY
        lastHint = if (needReduce) "wisterstep-spacing-tight" else ""
        refreshStage(needReduce)
        return state
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            clusterCount = 0,
            frameWidth = 0,
            spacing = 0,
            remainder = 0,
            needReduce = false,
            advisedCount = 0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(reduce: Boolean) {
        if (stage == StepStage.Failed) return
        stage = when {
            !configured -> StepStage.Empty
            reduce -> StepStage.Degraded
            else -> StepStage.Ready
        }
    }

    companion object {
        /** 间距基准：间距严格小于此值判需减串。 */
        const val SPACING_BOUND = 8

        /** 建议串数下限：排布再紧也至少保留一串。 */
        const val ADVISED_FLOOR = 1

        const val CODE_INVALID_INPUT = 1
    }
}
