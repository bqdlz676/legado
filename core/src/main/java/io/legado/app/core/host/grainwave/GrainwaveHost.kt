package io.legado.app.core.host.grainwave

/**
 * 波幅装配迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、波长、振幅、跨度合法性，非法落 Failed，不抛异常；
 * - 整纹单元数 = 跨度 整除 波长；峰谷间距 = 波长 整除 2（奇数波长向下取整）；
 * - 边缘残留 = 跨度 对 波长取余；残留非零且小于半周期时，需半周期补偿；
 * - 单元数不足两个记粗纹降级；四态 Ready / Degraded / Empty / Failed。
 */
class GrainwaveHost {

    /** 初始占位面孔：未量测。 */
    var state: GrainwaveFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GrainwaveStage = GrainwaveStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GrainwaveMark = GrainwaveMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GrainwaveStats = GrainwaveStats.Empty
        private set

    /** 是否完成过至少一次合法量测。 */
    private var measuredOnce: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；波幅口径只在本宿主管，壳层不直改面孔。 */
    fun dispatch(event: GrainwaveEvent): GrainwaveFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GrainwaveEvent.Measure -> onMeasure(
                event.wavelength,
                event.amplitude,
                event.span,
                event.nowMs,
            )
            GrainwaveEvent.Reset -> onReset()
        }
    }

    /** 一次波幅量测，装配对应面孔；校验与半周期折算只此一处落笔，保证残留判定与建议口径一致。 */
    fun measure(wavelength: Int, amplitude: Int, span: Int, nowMs: Long): GrainwaveFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "measure time is negative")
        }
        if (wavelength <= 0) {
            return markInvalid("non-positive-wavelength", "wavelength must be positive")
        }
        if (amplitude < 0) {
            return markInvalid("negative-amplitude", "amplitude is negative")
        }
        if (span <= 0) {
            return markInvalid("non-positive-span", "span must be positive")
        }
        measuredOnce = true

        val unitCount = span / wavelength
        val remainder = span - unitCount * wavelength
        val halfPeriod = wavelength / 2
        val needsCompensation = remainder != 0 && remainder < halfPeriod
        val coarse = unitCount < 2
        val flat = amplitude == 0

        val face = GrainwaveFace(
            wavelength = wavelength,
            amplitude = amplitude,
            span = span,
            peakValleySpacing = halfPeriod,
            unitCount = unitCount,
            remainder = remainder,
            halfPeriod = halfPeriod,
            needsHalfCompensation = needsCompensation,
            copyKey = "grainwave.texture",
            prompt = "纹理波长 $wavelength，振幅 $amplitude",
        )
        state = face

        when {
            coarse || flat || needsCompensation -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = GrainwaveMark.DEGRADED
                lastHint = when {
                    coarse -> "coarse"
                    flat -> "flat"
                    else -> "half-compensate"
                }
            }
            else -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = GrainwaveMark.READY
                lastHint = ""
            }
        }
        refreshStage()
        return state
    }

    private fun onMeasure(wavelength: Int, amplitude: Int, span: Int, nowMs: Long): GrainwaveFace =
        measure(wavelength, amplitude, span, nowMs)

    private fun markInvalid(hint: String, cause: String): GrainwaveFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = GrainwaveMark.INVALID
        lastHint = hint
        stage = GrainwaveStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): GrainwaveFace {
        state = emptyFace()
        measuredOnce = false
        stage = GrainwaveStage.Empty
        reason = ""
        lastMark = GrainwaveMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == GrainwaveStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> GrainwaveStage.Degraded
            !measuredOnce -> GrainwaveStage.Empty
            else -> GrainwaveStage.Ready
        }
    }

    private fun emptyFace(): GrainwaveFace = GrainwaveFace(
        wavelength = 0,
        amplitude = 0,
        span = 0,
        peakValleySpacing = 0,
        unitCount = 0,
        remainder = 0,
        halfPeriod = 0,
        needsHalfCompensation = false,
        copyKey = "",
        prompt = "",
    )
}
