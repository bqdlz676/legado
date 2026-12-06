package io.legado.app.ui2.skin.model

/**
 * 动效预算：弹簧参数、时长阶梯、粒子预算与降级阈值，纯数值可单测。
 *
 * @property springStiffness 弹簧刚度，必须 ≥0。
 * @property springDamping 弹簧阻尼，必须 ≥0。
 * @property durationShort 短动效时长（ms）。
 * @property durationMedium 中动效时长（ms），不得短于短动效。
 * @property durationLong 长动效时长（ms），不得短于中动效。
 * @property particleBudget 常规帧预算内同时在场的粒子数上限。
 * @property particleBudgetLowEnd 低端机粒子数上限，必须小于常规预算。
 * @property blurBudgetLowEnd 低端机是否关模糊（关模糊不砍粒子纹理本身）。
 * @property reduced 系统 / 用户降级开关：true 时所有时长归 0，动效瞬时切换。
 */
data class SkinMotion(
    val springStiffness: Float,
    val springDamping: Float,
    val durationShort: Int,
    val durationMedium: Int,
    val durationLong: Int,
    val particleBudget: Int,
    val particleBudgetLowEnd: Int,
    val blurBudgetLowEnd: Boolean,
    val reduced: Boolean,
) {

    /**
     * 非法值回落默认区间，返回修正副本，不抛异常：
     * 刚度 / 阻尼 / 预算不为负；时长单调递增；[reduced] 时时长全部归 0。
     */
    fun normalized(): SkinMotion {
        val stiffness = springStiffness.coerceAtLeast(0f)
        val damping = springDamping.coerceAtLeast(0f)
        val short = durationShort.coerceAtLeast(0)
        val medium = durationMedium.coerceAtLeast(short)
        val long = durationLong.coerceAtLeast(medium)
        val budget = particleBudget.coerceAtLeast(0)
        val lowBudget = particleBudgetLowEnd.coerceIn(0, budget)
        val (s, m, l) = if (reduced) Triple(0, 0, 0) else Triple(short, medium, long)
        return copy(
            springStiffness = stiffness,
            springDamping = damping,
            durationShort = s,
            durationMedium = m,
            durationLong = l,
            particleBudget = budget,
            particleBudgetLowEnd = lowBudget,
            reduced = reduced,
        )
    }
}
