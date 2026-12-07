package io.legado.app.core.host.magnolstep

/**
 * 玉兰纹枝上布花状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花数、枝长、花径 ≥0 合法，负值落 Failed；花数为零落 COUNT_ZERO，枝长为零落 LENGTH_ZERO，
 * 花径为零落 DIAMETER_ZERO；每花节距 = 枝长 / 花数（整数商，除法前先判花数为零）；
 * 末花余长 = 枝长 - 节距 × 花数；节距 < 花径判过密布 Degraded，建议花数按花径反推；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class MagnolstepHost {

    var state: StepResolution = defaultResolution()
        private set

    var stage: StepStage = StepStage.Empty
        private set

    var reasonCode: Int = 0
        private set

    var lastMark: StepMark = StepMark.READY
        private set

    var lastHint: String = ""
        private set

    var stats: MagnolstepStats = MagnolstepStats.Empty
        private set

    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        if (e.flowerCount < 0 || e.branchLength < 0 || e.flowerDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "magnolstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, countZeroCount = stats.countZeroCount + 1)
            lastMark = StepMark.COUNT_ZERO
            lastHint = "magnolstep-count-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.COUNT_ZERO, messageKey = "magnolstep-count-zero",
                adviceKey = "magnolstep-advice-set-count", resolved = false,
                flowerCount = 0, branchLength = e.branchLength, flowerDiameter = e.flowerDiameter,
                pitchPerFlower = 0, tailLength = 0, tooDense = true, advisedCount = DEFAULT_FLOWER_COUNT,
            )
            stage = StepStage.Empty
            return state
        }
        if (e.branchLength == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, lengthZeroCount = stats.lengthZeroCount + 1)
            lastMark = StepMark.LENGTH_ZERO
            lastHint = "magnolstep-length-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.LENGTH_ZERO, messageKey = "magnolstep-length-zero",
                adviceKey = "magnolstep-advice-set-length", resolved = false,
                flowerCount = e.flowerCount, branchLength = 0, flowerDiameter = e.flowerDiameter,
                pitchPerFlower = 0, tailLength = 0, tooDense = false, advisedCount = e.flowerCount,
            )
            stage = StepStage.Empty
            return state
        }
        if (e.flowerDiameter == 0) {
            val pitch = e.branchLength / e.flowerCount
            stats = stats.copy(emptyCount = stats.emptyCount + 1, diameterZeroCount = stats.diameterZeroCount + 1)
            lastMark = StepMark.DIAMETER_ZERO
            lastHint = "magnolstep-diameter-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.DIAMETER_ZERO, messageKey = "magnolstep-diameter-zero",
                adviceKey = "magnolstep-advice-set-diameter", resolved = false,
                flowerCount = e.flowerCount, branchLength = e.branchLength, flowerDiameter = 0,
                pitchPerFlower = pitch, tailLength = e.branchLength - pitch * e.flowerCount,
                tooDense = false, advisedCount = e.flowerCount,
            )
            stage = StepStage.Empty
            return state
        }
        val pitchPerFlower = e.branchLength / e.flowerCount
        val tailLength = e.branchLength - pitchPerFlower * e.flowerCount
        val tooDense = pitchPerFlower < e.flowerDiameter
        val advisedCount = if (tooDense) {
            val back = e.branchLength / e.flowerDiameter
            if (back < 1) 1 else back
        } else {
            e.flowerCount
        }
        if (tooDense) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1, denseCount = stats.denseCount + 1)
            lastMark = StepMark.TOO_DENSE
            lastHint = "magnolstep-too-dense"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.TOO_DENSE, messageKey = "magnolstep-too-dense",
                adviceKey = "magnolstep-advice-reduce-flower", resolved = false,
                flowerCount = e.flowerCount, branchLength = e.branchLength, flowerDiameter = e.flowerDiameter,
                pitchPerFlower = pitchPerFlower, tailLength = tailLength, tooDense = true,
                advisedCount = advisedCount,
            )
            stage = StepStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY, messageKey = "magnolstep-ready",
            adviceKey = "magnolstep-advice-none", resolved = true,
            flowerCount = e.flowerCount, branchLength = e.branchLength, flowerDiameter = e.flowerDiameter,
            pitchPerFlower = pitchPerFlower, tailLength = tailLength, tooDense = false,
            advisedCount = advisedCount,
        )
        stage = StepStage.Ready
        return state
    }

    private fun onReset(): StepResolution {
        state = defaultResolution()
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    private fun defaultResolution(): StepResolution = StepResolution(
        reason = StepReason.READY, messageKey = "", adviceKey = "", resolved = false,
        flowerCount = 0, branchLength = 0, flowerDiameter = 0, pitchPerFlower = 0,
        tailLength = 0, tooDense = false, advisedCount = 0,
    )

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val DEFAULT_FLOWER_COUNT = 4
    }
}
