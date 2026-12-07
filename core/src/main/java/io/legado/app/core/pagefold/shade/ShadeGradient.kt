package io.legado.app.core.pagefold.shade

/**
 * 明暗梯度求值回执。
 *
 * @property light 插值后的亮度系数；非法入参记 0
 * @property uClamped 参数位 u 越出 [0,1]、已被夹回端点
 * @property illegal 参数位或端点亮度非有限，结果不可用于成形
 */
data class GradientLight(
    val light: Double,
    val uClamped: Boolean,
    val illegal: Boolean,
)

/**
 * 折面明暗梯度：沿折面方向在两端亮度之间线性插值。
 *
 * 〔为什么需要本件〕折面从折痕到翻开侧受光不均，需要一条连续明暗过渡；梯度只做
 * 线性插值，端点亮度由上层按光源方向给定，本件不推算光源、不钳亮度值域（值域钳制
 * 交 [ShadeClamp]）。
 *
 * 〔规则〕
 * - 端点亮度任一非有限：[illegal]=true，亮度记 0（坏端点不出半明半暗的半成品）。
 * - u 非有限：[illegal]=true。
 * - u<0 或 u>1：夹到 0/1 并标 [uClamped]；区间内原样参与插值。
 *
 * 〔纯度承诺〕纯函数；同输入两次求值一致；无 IO、无 clock、无随机。
 */
object ShadeGradient {

    /**
     * 求参数位 u 处亮度。
     *
     * @param u 梯度参数位，理想 ∈[0,1]
     * @param lightAtStart u=0 端（折痕侧）亮度
     * @param lightAtEnd u=1 端（翻开侧）亮度
     */
    fun lightAt(u: Double, lightAtStart: Double, lightAtEnd: Double): GradientLight {
        val stopsFinite = lightAtStart.isFinite() && lightAtEnd.isFinite()
        if (!stopsFinite || !u.isFinite()) {
            return GradientLight(light = 0.0, uClamped = false, illegal = true)
        }
        val uClamped = u < ShadeSample.U_MIN || u > ShadeSample.U_MAX
        val uc = u.coerceIn(ShadeSample.U_MIN, ShadeSample.U_MAX)
        val light = lightAtStart + (lightAtEnd - lightAtStart) * uc
        return GradientLight(light = light, uClamped = uClamped, illegal = false)
    }
}
