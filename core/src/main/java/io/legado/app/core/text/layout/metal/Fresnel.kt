package io.legado.app.core.text.layout.metal

import kotlin.math.pow

/**
 * 菲涅尔式反射率：掠射角反射强、正对反射弱，金属边缘那圈亮边由这里出。
 *
 * 〔口径〕采用 Schlick 近似 R = f0 + (1−f0)·(1−cosθ)⁵：cosθ=1（正对）反射率退到 f0，
 * cosθ→0（掠射）反射率升到 1；f0 为正对基础反射率，取 (0,1) 开区间。
 * 〔钳制口径〕cosθ 越 [0,1] 钳制标 [FresnelResult.clamped]；f0 越 (0,1) 钳制标 clamped；
 * cosθ 贴近 0 时先抬到 [GRAZE_EPS] 极小正值再代入，避免除零与 (1−cosθ) 边界出 NaN，
 * 此时标 [FresnelResult.grazing]。
 * 本件只算反射率数值，不叠高光、不绘制。
 */
object Fresnel {

    /** 掠射保护极小值：cosθ 低于它一律抬到这里，保证幂次项与后续分母有正值可代。 */
    const val GRAZE_EPS: Double = 1e-6

    /** f0 下界保护：开区间左端不取 0，避免正对反射率整体塌成纯漫反射。 */
    const val F0_EPS: Double = 1e-6

    /**
     * 计算一次菲涅尔反射率。
     *
     * @param cosTheta 视线与法线夹角余弦，合法域 [0,1]。
     * @param f0 正对基础反射率，合法域 (0,1)。
     */
    fun reflectivity(cosTheta: Double, f0: Double): FresnelResult {
        var clamped = false
        var grazing = false

        var ct = cosTheta
        if (ct < 0.0) {
            ct = 0.0
            clamped = true
        } else if (ct > 1.0) {
            ct = 1.0
            clamped = true
        }
        // grazing 按原始值判：非负但贴近 0 才算掠射；负值只算越界钳制，不混记掠射。
        if (cosTheta in 0.0..GRAZE_EPS) grazing = true
        if (ct <= GRAZE_EPS) ct = GRAZE_EPS

        var f = f0
        if (f <= 0.0) {
            f = F0_EPS
            clamped = true
        } else if (f >= 1.0) {
            f = 1.0
            clamped = true
        }

        val reflectivity = f + (1.0 - f) * (1.0 - ct).pow(5.0)
        return FresnelResult(
            reflectivity = reflectivity.coerceIn(0.0, 1.0),
            cosTheta = ct,
            f0 = f,
            clamped = clamped,
            grazing = grazing,
        )
    }
}

/**
 * 一次菲涅尔计算结果。
 *
 * @property reflectivity 反射率，恒在 0..1。
 * @property cosTheta 钳并抬到保护值后的夹角余弦。
 * @property f0 钳后的正对基础反射率。
 * @property clamped cosθ 或 f0 是否越界被钳制。
 * @property grazing cosθ 是否贴近掠射角、被抬到极小正值保护。
 */
data class FresnelResult(
    val reflectivity: Double,
    val cosTheta: Double,
    val f0: Double,
    val clamped: Boolean,
    val grazing: Boolean,
)
