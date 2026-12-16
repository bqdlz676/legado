package io.legado.app.core.text.layout.reposition

import kotlin.math.abs

/**
 * 换版一致性校验结果：两次落点章内比例、漂移量、稳定性标记与容差来源。
 *
 * 〔可见口径〕标 [drifted] 时必须同时带 [beforeRatio] / [afterRatio] 两个落点，
 * 漂了要能看见，不许静默吞掉。
 */
data class PreserveResult(
    val beforeRatio: Double,
    val afterRatio: Double,
    val drift: Double,
    val stable: Boolean,
    val drifted: Boolean,
    val assumed: Boolean,
)

/**
 * 两次重定位落点一致性比对。
 *
 * 〔容差口径〕[toleranceRatio] ≤0 或非有限数时回落默认 [DEFAULT_TOLERANCE]，标 [assumed]；
 * 漂移 = |after.ratio − before.ratio|，差 ≤ 容差标 [stable]，超容差标 [drifted]。
 * 〔不变量〕本件为纯函数：同一对落点、同一容差两次调用逐值相等，无内部状态与随机量。
 */
object Preserve {
    /** 容差非法时的兜底默认值：章内 0.02。 */
    const val DEFAULT_TOLERANCE: Double = 0.02

    /** 比对两次落点；容差坏回落默认值并标 [assumed]。 */
    fun preserve(before: Relocation, after: Relocation, toleranceRatio: Double): PreserveResult {
        val assumed = !toleranceRatio.isFinite() || toleranceRatio <= 0.0
        val tolerance = if (assumed) DEFAULT_TOLERANCE else toleranceRatio
        val drift = abs(after.ratio - before.ratio)
        val stable = drift <= tolerance
        return PreserveResult(
            beforeRatio = before.ratio,
            afterRatio = after.ratio,
            drift = drift,
            stable = stable,
            drifted = !stable,
            assumed = assumed,
        )
    }
}
