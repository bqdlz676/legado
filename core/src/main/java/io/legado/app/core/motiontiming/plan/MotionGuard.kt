package io.legado.app.core.motiontiming.plan

import io.legado.app.core.motiontiming.curve.CurvePreset
import io.legado.app.core.motiontiming.curve.EasingCurve

/**
 * 计划列表兜底：空表补一条 220ms 标准曲线默认计划，
 * 保证任何时刻都有段可演，不留空白态。
 */
object MotionGuard {

    /** 兜底段时长（毫秒）：接近一次标准界面过渡的常用时长。 */
    private const val FALLBACK_DURATION_MS = 220L

    /** 兜底段名：固定标识，便于外层识别这是兜底计划。 */
    private const val FALLBACK_NAME = "default"

    /** 若非空原样返回；空表返回一条默认计划。 */
    fun ensure(plans: List<MotionPlan>): List<MotionPlan> {
        if (plans.isNotEmpty()) return plans
        val fallback = MotionPlan(
            name = FALLBACK_NAME,
            startMs = 0L,
            durationMs = FALLBACK_DURATION_MS,
            curve = EasingCurve(CurvePreset.STANDARD, FALLBACK_DURATION_MS),
        )
        return listOf(fallback)
    }
}
