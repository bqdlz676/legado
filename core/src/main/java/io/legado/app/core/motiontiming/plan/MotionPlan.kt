package io.legado.app.core.motiontiming.plan

import io.legado.app.core.motiontiming.curve.EasingCurve

/**
 * 单段时序计划：名称 + 起点毫秒 + 时长 + 曲线。
 * plan 只存数值模型，渲染与翻页由外层负责，本包不碰 UI 框架。
 */
data class MotionPlan(
    /** 段名，便于日志定位与调试，不参与进度计算。 */
    val name: String,
    /** 段起点（相对时序零点的毫秒），由编排器累加生成。 */
    val startMs: Long,
    /** 段时长（毫秒），<=0 时曲线层按零时长处理。 */
    val durationMs: Long,
    /** 本段缓动曲线，携带预设与时长。 */
    val curve: EasingCurve,
)
