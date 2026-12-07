package io.legado.app.core.host.wavecrest

/**
 * 峰列装配迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、波长、振幅、跨度合法性，非法落 Failed，不抛异常；
 * - 完整周期数 = 跨度 整除 波长；峰数 = 完整周期数 + 1（原点一座峰）；
 * - 峰距 = 波长；半波 = 波长 整除 2（奇数波长向下取整）；
 * - 末波残留 = 跨度 对 波长取余；残留非零且小于半波时需截半波；
 * - 峰数不足两座记单峰降级；四态 Ready / Degraded / Empty / Failed。
 */
class WavecrestHost {

    /** 初始占位面孔：未量测。 */
    var state: WavecrestFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WavecrestStage = WavecrestStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WavecrestMark = WavecrestMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WavecrestStats = WavecrestStats.Empty
        private set

    /** 是否完成过至少一次合法量测。 */
    private var measuredOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WavecrestEvent): WavecrestFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WavecrestEvent.Measure -> onMeasure(event.wavelength, event.amplitude, event.span, event.nowMs)
            WavecrestEvent.Reset -> onReset()
        }
    }

    /** 一次峰列量测，装配对应面孔。 */
    fun measure(wavelength: Int, amplitude: Int, span: Int, nowMs: Long): WavecrestFace {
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

        val fullPeriods = span / wavelength
        val remainder = span - fullPeriods * wavelength
        val halfWave = wavelength / 2
        val crestCount = fullPeriods + 1
        val crestSpacing = wavelength
        val needsHalfClip = remainder != 0 && remainder < halfWave
        val coarse = crestCount < 2
        val flat = amplitude == 0

        val face = WavecrestFace(
            wavelength = wavelength,
            amplitude = amplitude,
            span = span,
            crestCount = crestCount,
            crestSpacing = crestSpacing,
            remainder = remainder,
            halfWave = halfWave,
            needsHalfClip = needsHalfClip,
            copyKey = "wavecrest.crest",
            prompt = "波长 $wavelength，振幅 $amplitude，峰数 $crestCount",
        )
        state = face

        when {
            coarse || flat || needsHalfClip -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = WavecrestMark.DEGRADED
                lastHint = when {
                    coarse -> "coarse"
                    flat -> "flat"
                    else -> "half-clip"
                }
            }
            else -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = WavecrestMark.READY
                lastHint = ""
            }
        }
        refreshStage()
        return state
    }

    private fun onMeasure(wavelength: Int, amplitude: Int, span: Int, nowMs: Long): WavecrestFace =
        measure(wavelength, amplitude, span, nowMs)

    private fun markInvalid(hint: String, cause: String): WavecrestFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = WavecrestMark.INVALID
        lastHint = hint
        stage = WavecrestStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): WavecrestFace {
        state = emptyFace()
        measuredOnce = false
        stage = WavecrestStage.Empty
        reason = ""
        lastMark = WavecrestMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == WavecrestStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> WavecrestStage.Degraded
            !measuredOnce -> WavecrestStage.Empty
            else -> WavecrestStage.Ready
        }
    }

    private fun emptyFace(): WavecrestFace = WavecrestFace(
        wavelength = 0,
        amplitude = 0,
        span = 0,
        crestCount = 0,
        crestSpacing = 0,
        remainder = 0,
        halfWave = 0,
        needsHalfClip = false,
        copyKey = "",
        prompt = "",
    )
}
