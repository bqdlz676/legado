package io.legado.app.core.text.layout.goldbar

import kotlin.math.abs
import kotlin.math.sign

/**
 * 越界拖拽回弹：越界段按阻力减速，透出量有硬上限，残余归上层惯性/回弹过渡。
 *
 * 〔减速口径〕透出量 = rawDelta × resistance；resistance ∈ (0,1)，默认
 * [DEFAULT_RESISTANCE]；越界阻力钳回默认并标 [clamped]。
 * 〔上限口径〕maxStretchPx ≤0 或非有限钳默认 [DEFAULT_MAX_STRETCH_PX] 并标 [clamped]；
 * 透出量绝对值不超上限，方向随原 delta。
 * 〔残余口径〕residual = rawDelta − overshoot；被阻力吃掉的部分留给上层做回弹余量，
 * 本层不做动画、不记时间轴。
 */
object Overscroll {

    /** 默认越界硬上限（px）。 */
    const val DEFAULT_MAX_STRETCH_PX: Double = 48.0

    /** 默认阻力系数：越界段只透出三成五。 */
    const val DEFAULT_RESISTANCE: Double = 0.35

    fun rubber(
        rawDeltaPx: Double,
        maxStretchPx: Double,
        resistance: Double = DEFAULT_RESISTANCE,
    ): OverscrollResult {
        var clamped = false

        val cap = if (!maxStretchPx.isFinite() || maxStretchPx <= 0.0) {
            clamped = true
            DEFAULT_MAX_STRETCH_PX
        } else {
            maxStretchPx
        }

        val resistanceBad = !resistance.isFinite() || resistance <= 0.0 || resistance >= 1.0
        val r = if (resistanceBad) {
            clamped = true
            DEFAULT_RESISTANCE
        } else {
            resistance
        }

        if (!rawDeltaPx.isFinite()) {
            return OverscrollResult(overshootPx = 0.0, residualPx = 0.0, clamped = clamped)
        }

        val decelerated = rawDeltaPx * r
        val overshoot = sign(decelerated) * abs(decelerated).coerceAtMost(cap)
        val residual = rawDeltaPx - overshoot
        return OverscrollResult(overshootPx = overshoot, residualPx = residual, clamped = clamped)
    }
}

/**
 * 回弹结果。
 *
 * @property overshootPx 透出轨道外的回弹量（带方向，px）。
 * @property residualPx 残余拖拽量 = 原始 delta − 透出量；交上层惯性段。
 * @property clamped 上限或阻力被钳制过。
 */
data class OverscrollResult(
    val overshootPx: Double,
    val residualPx: Double,
    val clamped: Boolean,
)
