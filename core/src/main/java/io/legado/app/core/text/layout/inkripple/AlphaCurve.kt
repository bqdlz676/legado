package io.legado.app.core.text.layout.inkripple

/**
 * 不透明度曲线：先升后降，峰值位置可注入。
 *
 * 口径：
 *  - 0 → 峰值进度升到满幅，峰值 → 1 线性回落；默认峰值在寿命 0.2 处（快起慢收）；
 *  - peak 越 [0,1] 钳到边界并标 [AlphaResult.clamped]；
 *  - 进度超 1（已到寿）返 0；出生前返 0；非法波纹返 0。
 */
object AlphaCurve {

    /** 默认峰值进度：寿命两成处达到最浓。 */
    const val DEFAULT_PEAK: Double = 0.2

    /**
     * @param ripple 波纹快照。
     * @param nowMs 当前时刻（毫秒）。
     * @param peak 峰值进度位置 ∈ [0,1]；越界钳制。
     */
    fun alphaAt(
        ripple: Ripple,
        nowMs: Long,
        peak: Double = DEFAULT_PEAK,
    ): AlphaResult {
        val peakBad = !peak.isFinite() || peak < 0.0 || peak > 1.0
        val p0 = if (peakBad) peak.coerceIn(0.0, 1.0) else peak

        if (ripple.invalid || nowMs < ripple.bornMs) {
            return AlphaResult(0.0, clamped = peakBad)
        }

        val raw = (nowMs - ripple.bornMs).toDouble() / ripple.lifeMs
        if (raw > 1.0) {
            // 已过寿：环散尽，不透明度归零，不再残留尾影。
            return AlphaResult(0.0, clamped = peakBad)
        }
        val p = raw.coerceIn(0.0, 1.0)
        val alpha = when {
            p <= p0 -> if (p0 <= 0.0) 1.0 else p / p0
            else -> if (p0 >= 1.0) 0.0 else (1.0 - p) / (1.0 - p0)
        }
        return AlphaResult(alpha.coerceIn(0.0, 1.0), clamped = peakBad)
    }
}

/**
 * @param alpha 不透明度 0..1。
 * @param clamped 峰值位置越界被钳制时为真。
 */
data class AlphaResult(
    val alpha: Double,
    val clamped: Boolean,
)
