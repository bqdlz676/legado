package io.legado.app.core.host.daphneform

/**
 * 瑞香纹花簇配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：簇数、簇径 ≥0 合法，负值落 Failed；簇数为零落 COUNT_ZERO，簇径为零落 DIAMETER_ZERO；
 * 每花步距 = 基准分度 / 簇数（整数商，除法前先判簇数为零）；簇内层数 = 簇径 / 步距（步距先判零）；
 * 步距 < 簇径判过密布 Degraded，建议簇数按簇径反推；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class DaphneformHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        clusterCount = 0,
        clusterDiameter = 0,
        perFlowerStep = 0,
        layerCount = 0,
        tooDense = false,
        baseSpan = BASE_SPAN,
        advisedCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DaphneformStats = DaphneformStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口。
     * 每来一条事件先累计 eventTotal 再分派，统计计数与判定路径解耦，复位后累计读数仍可追溯全部过往事件。
     */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        if (e.clusterCount < 0 || e.clusterDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "daphneform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.clusterCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = FormMark.COUNT_ZERO
            lastHint = "daphneform-count-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.COUNT_ZERO,
                messageKey = "daphneform-count-zero",
                adviceKey = "daphneform-advice-set-count",
                resolved = false,
                clusterCount = 0,
                clusterDiameter = e.clusterDiameter,
                perFlowerStep = 0,
                layerCount = 0,
                tooDense = true,
                baseSpan = BASE_SPAN,
                advisedCount = DEFAULT_CLUSTER_COUNT,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.clusterDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diameterZeroCount = stats.diameterZeroCount + 1,
            )
            lastMark = FormMark.DIAMETER_ZERO
            lastHint = "daphneform-diameter-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.DIAMETER_ZERO,
                messageKey = "daphneform-diameter-zero",
                adviceKey = "daphneform-advice-set-diameter",
                resolved = false,
                clusterCount = e.clusterCount,
                clusterDiameter = 0,
                perFlowerStep = BASE_SPAN / e.clusterCount,
                layerCount = 0,
                tooDense = false,
                baseSpan = BASE_SPAN,
                advisedCount = e.clusterCount,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val perFlowerStep = BASE_SPAN / e.clusterCount
        val layerCount = if (perFlowerStep > 0) e.clusterDiameter / perFlowerStep else 0
        val tooDense = perFlowerStep < e.clusterDiameter
        val advisedCount = if (tooDense) {
            val back = BASE_SPAN / e.clusterDiameter
            if (back < 1) 1 else back
        } else {
            e.clusterCount
        }
        if (tooDense) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                denseCount = stats.denseCount + 1,
            )
            lastMark = FormMark.TOO_DENSE
            lastHint = "daphneform-too-dense"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.TOO_DENSE,
                messageKey = "daphneform-too-dense",
                adviceKey = "daphneform-advice-reduce-count",
                resolved = false,
                clusterCount = e.clusterCount,
                clusterDiameter = e.clusterDiameter,
                perFlowerStep = perFlowerStep,
                layerCount = layerCount,
                tooDense = true,
                baseSpan = BASE_SPAN,
                advisedCount = advisedCount,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "daphneform-ready",
            adviceKey = "daphneform-advice-none",
            resolved = true,
            clusterCount = e.clusterCount,
            clusterDiameter = e.clusterDiameter,
            perFlowerStep = perFlowerStep,
            layerCount = layerCount,
            tooDense = false,
            baseSpan = BASE_SPAN,
            advisedCount = advisedCount,
        )
        configured = true
        stage = FormStage.Ready
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            clusterCount = 0,
            clusterDiameter = 0,
            perFlowerStep = 0,
            layerCount = 0,
            tooDense = false,
            baseSpan = BASE_SPAN,
            advisedCount = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val BASE_SPAN = 360
        const val DEFAULT_CLUSTER_COUNT = 6
    }
}
