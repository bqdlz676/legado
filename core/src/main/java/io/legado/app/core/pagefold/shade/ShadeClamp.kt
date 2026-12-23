package io.legado.app.core.pagefold.shade

/**
 * 亮度端点钳制回执。
 *
 * @property light 收口后的亮度系数，恒在 [LO, HI]
 * @property clamped 原亮度越出值域、已被夹回端点
 * @property illegalFallback 原亮度非有限（NaN / ±Inf），已回落暗部下限
 */
data class ClampedLight(
    val light: Double,
    val clamped: Boolean,
    val illegalFallback: Boolean,
)

/**
 * 渐变端点钳制：把亮度系数收进有效值域，防死黑与过曝。
 *
 * 〔为什么需要本件〕梯度插值与背光乘算叠加后，亮度可能落到负值或大于 1；渲染层若收到
 * 越界值会出现死黑块或泛白高光。本件是明暗链最后一道收口，非有限值回落下限而不是
 * 带进渲染帧。
 *
 * 〔规则〕
 * - 亮度非有限：[illegalFallback]=true，回落 [LO]（暗部留一层绢面底色，不死黑）。
 * - 亮度 < LO 或 > HI：夹回端点并标 [clamped]。
 * - 区间内原样带回。
 *
 * 〔纯度承诺〕纯函数；无 IO、无 clock、无随机。
 */
object ShadeClamp {

    /** 亮度下限：暗部不死黑，保留绢面最低可见底色。 */
    const val LO: Double = 0.08

    /** 亮度上限：原色不提亮，防止高光泛白。 */
    const val HI: Double = 1.0

    /**
     * 钳制单个亮度系数。
     *
     * @param light 待收口亮度
     */
    fun clamp(light: Double): ClampedLight {
        if (!light.isFinite()) {
            return ClampedLight(light = LO, clamped = false, illegalFallback = true)
        }
        val clamped = light < LO || light > HI
        val out = light.coerceIn(LO, HI)
        return ClampedLight(light = out, clamped = clamped, illegalFallback = false)
    }
}
