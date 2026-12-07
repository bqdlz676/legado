package io.legado.app.core.host.magnolweight

/**
 * 玉兰纹压深纸厚状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：压深、纸厚 ≥0 合法，负值落 Failed；压深为零落 DEPTH_ZERO，纸厚为零落 PAPER_ZERO；
 * 压穿阈值 = 纸厚 × 3 / 5（整数商，除法前先判纸厚为零）；凸高 = 压深 - 纸厚 / 5，扣损后不为负；
 * 压深 > 阈值判压穿落 Degraded，建议压深回到阈值；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class MagnolweightHost {

    var state: WeightResolution = defaultResolution()
        private set

    var stage: WeightStage = WeightStage.Empty
        private set

    var reasonCode: Int = 0
        private set

    var lastMark: WeightMark = WeightMark.READY
        private set

    var lastHint: String = ""
        private set

    var stats: MagnolweightStats = MagnolweightStats.Empty
        private set

    fun dispatch(event: WeightEvent): WeightResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Inspect -> onInspect(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: WeightEvent.Inspect): WeightResolution {
        if (e.pressDepth < 0 || e.paperThickness < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "magnolweight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WeightStage.Failed
            return state
        }
        if (e.pressDepth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, depthZeroCount = stats.depthZeroCount + 1)
            lastMark = WeightMark.DEPTH_ZERO
            lastHint = "magnolweight-depth-zero"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.DEPTH_ZERO, messageKey = "magnolweight-depth-zero",
                adviceKey = "magnolweight-advice-set-depth", resolved = false,
                pressDepth = 0, paperThickness = e.paperThickness, embossHeight = 0,
                threshold = 0, punctured = false, suggestedDepth = 0,
            )
            stage = WeightStage.Empty
            return state
        }
        if (e.paperThickness == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, paperZeroCount = stats.paperZeroCount + 1)
            lastMark = WeightMark.PAPER_ZERO
            lastHint = "magnolweight-paper-zero"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.PAPER_ZERO, messageKey = "magnolweight-paper-zero",
                adviceKey = "magnolweight-advice-set-paper", resolved = false,
                pressDepth = e.pressDepth, paperThickness = 0, embossHeight = e.pressDepth,
                threshold = 0, punctured = false, suggestedDepth = e.pressDepth,
            )
            stage = WeightStage.Empty
            return state
        }
        val threshold = e.paperThickness * PUNCTURE_NUM / PUNCTURE_DEN
        val rawHeight = e.pressDepth - e.paperThickness / CRUSH_DIV
        val embossHeight = if (rawHeight < 0) 0 else rawHeight
        val punctured = e.pressDepth > threshold
        val suggestedDepth = if (punctured) threshold else e.pressDepth
        if (punctured) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1, punctureCount = stats.punctureCount + 1)
            lastMark = WeightMark.PUNCTURED
            lastHint = "magnolweight-punctured"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.PUNCTURED, messageKey = "magnolweight-punctured",
                adviceKey = "magnolweight-advice-lower-depth", resolved = false,
                pressDepth = e.pressDepth, paperThickness = e.paperThickness, embossHeight = embossHeight,
                threshold = threshold, punctured = true, suggestedDepth = suggestedDepth,
            )
            stage = WeightStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = WeightMark.READY
        lastHint = ""
        reasonCode = 0
        state = WeightResolution(
            reason = WeightReason.READY, messageKey = "magnolweight-ready",
            adviceKey = "magnolweight-advice-none", resolved = true,
            pressDepth = e.pressDepth, paperThickness = e.paperThickness, embossHeight = embossHeight,
            threshold = threshold, punctured = false, suggestedDepth = suggestedDepth,
        )
        stage = WeightStage.Ready
        return state
    }

    private fun onReset(): WeightResolution {
        state = defaultResolution()
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    private fun defaultResolution(): WeightResolution = WeightResolution(
        reason = WeightReason.READY, messageKey = "", adviceKey = "", resolved = false,
        pressDepth = 0, paperThickness = 0, embossHeight = 0, threshold = 0,
        punctured = false, suggestedDepth = 0,
    )

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CRUSH_DIV = 5
        const val PUNCTURE_NUM = 3
        const val PUNCTURE_DEN = 5
    }
}
