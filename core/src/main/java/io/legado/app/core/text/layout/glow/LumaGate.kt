package io.legado.app.core.text.layout.glow

/**
 * 亮度过门结果：该样本参与辉光的强度（0..1），与样本亮度是否被钳制。
 *
 * @property strength 参与强度：0 不进辉光，1 全强度，带内平滑过渡。
 * @property clamped 样本亮度越界（含非有限）被钳到 0。
 */
data class GateResult(
    val strength: Double,
    val clamped: Boolean,
)

/**
 * 亮度阈值过门：只放行阈值以上的亮部进辉光，暗部不掺光，避免满屏发白。
 */
object LumaGate {

    /** 阈值两侧软过渡带宽（占亮度比）；带内平滑插值，避免阈值切成一条硬边。 */
    private const val SOFT_BAND: Double = 0.1

    /** 外层级带宽放宽系数：越靠外的光晕越柔，过门边缘不跟内层一样锐。 */
    private const val LEVEL_BAND_GROWTH: Double = 0.1

    /**
     * 判样本亮度是否参与辉光。低于下沿强度 0，高于上沿强度 1，带内走 smoothstep
     * （t²·(3−2t)），中点回落 0.5 且二阶过零，边缘无硬折。
     * sampleLum 越 [0,1]（含非有限）一律钳 0 并标 [clamped]；thresholdLum 越界
     * 防御性回收到 [0,1]，不另行留痕（阈值合法性归 [GlowSpec]）。
     *
     * @param level 层级下标：外层级带宽略放宽，让外层光晕更散更柔。
     * @param thresholdLum 亮度阈值（[0,1]）。
     * @param sampleLum 样本亮度（[0,1]）。
     */
    fun gate(level: Int, thresholdLum: Double, sampleLum: Double): GateResult {
        val clamped = !sampleLum.isFinite() || sampleLum !in 0.0..1.0
        // 越界（含 >1）按派单口径钳 0：亮部采样若传错通道值，不抬成满强度冒充高光。
        val sample = if (clamped) 0.0 else sampleLum

        val threshold = thresholdLum.coerceIn(0.0, 1.0)
        val band = SOFT_BAND * (1.0 + level.coerceAtLeast(0) * LEVEL_BAND_GROWTH)
        val lo = (threshold - band).coerceAtLeast(0.0)
        val hi = (threshold + band).coerceAtMost(1.0)

        val t = if (hi > lo) {
            ((sample - lo) / (hi - lo)).coerceIn(0.0, 1.0)
        } else {
            if (sample >= threshold) 1.0 else 0.0
        }
        val strength = t * t * (3.0 - 2.0 * t)
        return GateResult(strength, clamped)
    }
}
