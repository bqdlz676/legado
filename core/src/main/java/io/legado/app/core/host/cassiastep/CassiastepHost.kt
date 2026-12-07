package io.legado.app.core.host.cassiastep

/**
 * 木犀纹簇距排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：簇数、本宽、花径 ≥0 合法，负值落 Failed；簇数为零落 COUNT_ZERO，本宽为零落 WIDTH_ZERO，
 * 花径为零落 DIAMETER_ZERO；可布宽 = 本宽 - 花径；每簇间距 = 可布宽 / 簇数（整数商，除数先判零）；
 * 末簇余宽 = 可布宽 - 间距 × 簇数；间距 < 花径判需减簇落 Degraded；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class CassiastepHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        clusterCount = 0,
        sheetWidth = 0,
        flowerDiameter = 0,
        perGap = 0,
        tailRemain = 0,
        needReduce = false,
        advisedClusters = 0,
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
    var stats: CassiastepStats = CassiastepStats.Empty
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
        if (e.clusterCount < 0 || e.sheetWidth < 0 || e.flowerDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "cassiastep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.clusterCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = StepMark.COUNT_ZERO
            lastHint = "cassiastep-count-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.COUNT_ZERO,
                messageKey = "cassiastep-count-zero",
                adviceKey = "cassiastep-advice-set-count",
                resolved = false,
                clusterCount = 0,
                sheetWidth = e.sheetWidth,
                flowerDiameter = e.flowerDiameter,
                perGap = 0,
                tailRemain = 0,
                needReduce = true,
                advisedClusters = DEFAULT_CLUSTER_COUNT,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.sheetWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                widthZeroCount = stats.widthZeroCount + 1,
            )
            lastMark = StepMark.WIDTH_ZERO
            lastHint = "cassiastep-width-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.WIDTH_ZERO,
                messageKey = "cassiastep-width-zero",
                adviceKey = "cassiastep-advice-set-width",
                resolved = false,
                clusterCount = e.clusterCount,
                sheetWidth = 0,
                flowerDiameter = e.flowerDiameter,
                perGap = 0,
                tailRemain = 0,
                needReduce = false,
                advisedClusters = e.clusterCount,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.DIAMETER_ZERO
            lastHint = "cassiastep-diameter-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.DIAMETER_ZERO,
                messageKey = "cassiastep-diameter-zero",
                adviceKey = "cassiastep-advice-set-diameter",
                resolved = false,
                clusterCount = e.clusterCount,
                sheetWidth = e.sheetWidth,
                flowerDiameter = 0,
                perGap = 0,
                tailRemain = 0,
                needReduce = false,
                advisedClusters = e.clusterCount,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val usable = e.sheetWidth - e.flowerDiameter
        val perGap = usable / e.clusterCount
        val tailRemain = usable - perGap * e.clusterCount
        val needReduce = perGap < e.flowerDiameter
        val advisedClusters = if (needReduce) {
            val pair = e.flowerDiameter * 2
            val back = e.sheetWidth / pair
            if (back < 1) 1 else back
        } else {
            e.clusterCount
        }
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = StepMark.TOO_MANY
            lastHint = "cassiastep-too-many"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.TOO_MANY,
                messageKey = "cassiastep-too-many",
                adviceKey = "cassiastep-advice-reduce-clusters",
                resolved = false,
                clusterCount = e.clusterCount,
                sheetWidth = e.sheetWidth,
                flowerDiameter = e.flowerDiameter,
                perGap = perGap,
                tailRemain = tailRemain,
                needReduce = true,
                advisedClusters = advisedClusters,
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
            messageKey = "cassiastep-ready",
            adviceKey = "cassiastep-advice-none",
            resolved = true,
            clusterCount = e.clusterCount,
            sheetWidth = e.sheetWidth,
            flowerDiameter = e.flowerDiameter,
            perGap = perGap,
            tailRemain = tailRemain,
            needReduce = false,
            advisedClusters = advisedClusters,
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
            clusterCount = 0,
            sheetWidth = 0,
            flowerDiameter = 0,
            perGap = 0,
            tailRemain = 0,
            needReduce = false,
            advisedClusters = 0,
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
        const val DEFAULT_CLUSTER_COUNT = 4
    }
}
