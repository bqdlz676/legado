package io.legado.app.ui2.page.gesture

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui2.page.curl.CurlGeometry
import io.legado.app.ui2.skin.model.SkinMotion

/**
 * 翻页动画快照：折角弧度从 [from] 收到 [to]，时长 [durationMs]，曲线 [easing]。
 * 纯数据，可单测。
 */
data class TurnAnim(
    val from: Float,
    val to: Float,
    val durationMs: Int,
    val easing: FloatArray,
)

/**
 * 由折角几何与动效预算生成翻页动画。
 *
 * - `motion.reduced` 为 true：时长归 0，直接跳页，不补间；
 * - 否则时长取翻页档 [ComponentPalette.DURATION_TURN]（400ms），曲线取
 *   [ComponentPalette.PAGE_TURN_EASING]（cubic-bezier(0.4,0,0.2,1)），弧度收平到 0（页面落定）。
 */
fun turnAnimFor(g: CurlGeometry, motion: SkinMotion): TurnAnim {
    val duration = if (motion.reduced) 0 else ComponentPalette.DURATION_TURN
    return TurnAnim(
        from = g.angle,
        to = 0f,
        durationMs = duration,
        easing = ComponentPalette.PAGE_TURN_EASING,
    )
}
