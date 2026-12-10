package io.legado.app.core.host.waveblank

/**
 * 空态审查迁移器（纯 JVM，可单测；全程整数，不抛异常）。
 *
 * 判定口径：
 * - 先判时刻合法性；再依次收口波长为 0、振幅非法、版心为 0 三种空态；
 * - 波长为 0 / 版心为 0 落 Empty 空态，带文案键与建议；振幅为负落 Failed；
 * - 波长为负 / 版心为负同落 Failed；参数齐备但振幅为 0 记平纹降级；
 * - 四态 Ready / Degraded / Empty / Failed。
 */
class WaveblankHost {

    /** 初始占位面孔：未审查。 */
    var state: WaveblankFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WaveblankStage = WaveblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WaveblankMark = WaveblankMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WaveblankStats = WaveblankStats.Empty
        private set

    /** 是否完成过至少一次齐备审查。 */
    private var auditedOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WaveblankEvent): WaveblankFace {
        return when (event) {
            is WaveblankEvent.Audit -> onAudit(event.wavelength, event.amplitude, event.pageWidth, event.nowMs)
            WaveblankEvent.Reset -> onReset()
        }
    }

    /** 一次空态审查，装配对应面孔。 */
    fun audit(wavelength: Int, amplitude: Int, pageWidth: Int, nowMs: Long): WaveblankFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (nowMs < 0L) {
            return markInvalid("negative-time", "audit time is negative")
        }
        if (wavelength == 0) {
            return blankFace(wavelength, amplitude, pageWidth, KIND_WAVE_ZERO, SUG_WAVE_ZERO)
        }
        if (wavelength < 0) {
            return markInvalid("non-positive-wavelength", "wavelength must be positive")
        }
        if (amplitude < 0) {
            return illegalAmplitude(wavelength, amplitude, pageWidth)
        }
        if (pageWidth == 0) {
            return blankFace(wavelength, amplitude, pageWidth, KIND_WIDTH_ZERO, SUG_WIDTH_ZERO)
        }
        if (pageWidth < 0) {
            return markInvalid("non-positive-pagewidth", "page width must be positive")
        }
        auditedOnce = true

        val flat = amplitude == 0
        val face = WaveblankFace(
            wavelength = wavelength,
            amplitude = amplitude,
            pageWidth = pageWidth,
            blankKind = KIND_NONE,
            copyKey = "",
            suggestion = "",
            prompt = "波纹参数齐备",
        )
        state = face

        when {
            flat -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = WaveblankMark.DEGRADED
                lastHint = "flat"
            }
            else -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = WaveblankMark.READY
                lastHint = ""
            }
        }
        refreshStage()
        return state
    }

    private fun onAudit(wavelength: Int, amplitude: Int, pageWidth: Int, nowMs: Long): WaveblankFace =
        audit(wavelength, amplitude, pageWidth, nowMs)

    private fun blankFace(
        wavelength: Int,
        amplitude: Int,
        pageWidth: Int,
        kind: String,
        suggestion: String,
    ): WaveblankFace {
        stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
        val face = WaveblankFace(
            wavelength = wavelength,
            amplitude = amplitude,
            pageWidth = pageWidth,
            blankKind = kind,
            copyKey = messageKeyOf(kind),
            suggestion = suggestion,
            prompt = "空态待补：$suggestion",
        )
        state = face
        lastMark = WaveblankMark.EMPTY
        lastHint = kind
        stage = WaveblankStage.Empty
        reason = ""
        return face
    }

    private fun illegalAmplitude(wavelength: Int, amplitude: Int, pageWidth: Int): WaveblankFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        val face = WaveblankFace(
            wavelength = wavelength,
            amplitude = amplitude,
            pageWidth = pageWidth,
            blankKind = KIND_AMP_ILLEGAL,
            copyKey = messageKeyOf(KIND_AMP_ILLEGAL),
            suggestion = SUG_AMP_ILLEGAL,
            prompt = "振幅非法：$SUG_AMP_ILLEGAL",
        )
        state = face
        lastMark = WaveblankMark.INVALID
        lastHint = "amplitude-illegal"
        stage = WaveblankStage.Failed
        reason = "amplitude is negative"
        return face
    }

    private fun markInvalid(hint: String, cause: String): WaveblankFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = WaveblankMark.INVALID
        lastHint = hint
        stage = WaveblankStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): WaveblankFace {
        state = emptyFace()
        auditedOnce = false
        stage = WaveblankStage.Empty
        reason = ""
        lastMark = WaveblankMark.PLAIN
        lastHint = ""
        stats = WaveblankStats.Empty
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == WaveblankStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> WaveblankStage.Degraded
            !auditedOnce -> WaveblankStage.Empty
            else -> WaveblankStage.Ready
        }
    }

    /** 空态种类到文案键的收口映射：键名稳定，供界面层按键取文案。 */
    private fun messageKeyOf(kind: String): String = when (kind) {
        KIND_WAVE_ZERO -> "waveblank.wavelength.zero"
        KIND_AMP_ILLEGAL -> "waveblank.amplitude.illegal"
        KIND_WIDTH_ZERO -> "waveblank.pagewidth.zero"
        else -> ""
    }

    private fun emptyFace(): WaveblankFace = WaveblankFace(
        wavelength = 0,
        amplitude = 0,
        pageWidth = 0,
        blankKind = "",
        copyKey = "",
        suggestion = "",
        prompt = "",
    )

    companion object {
        /** 空态种类：无 / 波长为 0 / 振幅非法 / 版心为 0。 */
        private const val KIND_NONE = "none"
        private const val KIND_WAVE_ZERO = "wavelength-zero"
        private const val KIND_AMP_ILLEGAL = "amplitude-illegal"
        private const val KIND_WIDTH_ZERO = "pagewidth-zero"

        /** 三种空态的修复建议，随面孔一并带出。 */
        private const val SUG_WAVE_ZERO = "请把波纹波长设定为大于 0 的整数"
        private const val SUG_AMP_ILLEGAL = "振幅不得为负，请改为非负整数"
        private const val SUG_WIDTH_ZERO = "版心宽度为 0，请先校准版心宽度"
    }
}
