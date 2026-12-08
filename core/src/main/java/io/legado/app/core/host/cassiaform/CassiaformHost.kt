package io.legado.app.core.host.cassiaform

/**
 * 木犀纹花粒配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：粒数、花径 ≥0 合法，负值落 Failed；粒数为零落 COUNT_ZERO，花径为零落 DIAMETER_ZERO；
 * 每粒步距 = 基准分度 / 粒数（整数商，除法前先判粒数为零）；簇径 = 花径 + 步距 ×（粒数 - 1）；
 * 步距 < 花径判过密布 Degraded，建议粒数按花径反推；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class CassiaformHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        seedCount = 0,
        flowerDiameter = 0,
        perSeedStep = 0,
        clusterDiameter = 0,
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
    var stats: CassiaformStats = CassiaformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        if (e.seedCount < 0 || e.flowerDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "cassiaform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.seedCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = FormMark.COUNT_ZERO
            lastHint = "cassiaform-count-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.COUNT_ZERO,
                messageKey = "cassiaform-count-zero",
                adviceKey = "cassiaform-advice-set-count",
                resolved = false,
                seedCount = 0,
                flowerDiameter = e.flowerDiameter,
                perSeedStep = 0,
                clusterDiameter = 0,
                tooDense = true,
                baseSpan = BASE_SPAN,
                advisedCount = DEFAULT_SEED_COUNT,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                diameterZeroCount = stats.diameterZeroCount + 1,
            )
            lastMark = FormMark.DIAMETER_ZERO
            lastHint = "cassiaform-diameter-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.DIAMETER_ZERO,
                messageKey = "cassiaform-diameter-zero",
                adviceKey = "cassiaform-advice-set-diameter",
                resolved = false,
                seedCount = e.seedCount,
                flowerDiameter = 0,
                perSeedStep = BASE_SPAN / e.seedCount,
                clusterDiameter = 0,
                tooDense = false,
                baseSpan = BASE_SPAN,
                advisedCount = e.seedCount,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val perSeedStep = BASE_SPAN / e.seedCount
        val clusterDiameter = e.flowerDiameter + perSeedStep * (e.seedCount - 1)
        val tooDense = perSeedStep < e.flowerDiameter
        val advisedCount = if (tooDense) {
            val back = BASE_SPAN / e.flowerDiameter
            if (back < 1) 1 else back
        } else {
            e.seedCount
        }
        if (tooDense) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                denseCount = stats.denseCount + 1,
            )
            lastMark = FormMark.TOO_DENSE
            lastHint = "cassiaform-too-dense"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.TOO_DENSE,
                messageKey = "cassiaform-too-dense",
                adviceKey = "cassiaform-advice-reduce-count",
                resolved = false,
                seedCount = e.seedCount,
                flowerDiameter = e.flowerDiameter,
                perSeedStep = perSeedStep,
                clusterDiameter = clusterDiameter,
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
            messageKey = "cassiaform-ready",
            adviceKey = "cassiaform-advice-none",
            resolved = true,
            seedCount = e.seedCount,
            flowerDiameter = e.flowerDiameter,
            perSeedStep = perSeedStep,
            clusterDiameter = clusterDiameter,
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
            seedCount = 0,
            flowerDiameter = 0,
            perSeedStep = 0,
            clusterDiameter = 0,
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
        const val DEFAULT_SEED_COUNT = 6
    }
}
