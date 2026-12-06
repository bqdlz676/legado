package io.legado.app.ui2.page.gesture

import io.legado.app.ui2.page.curl.CurlGeometry
import io.legado.app.ui2.skin.model.SkinMotion

/**
 * 翻页动画快照：折角弧度从 [from] 收到 [to]，时长 [durationMs]。
 * 纯数据，可单测。
 */
data class TurnAnim(
    val from: Float,
    val to: Float,
    val durationMs: Int,
)

/**
 * 由折角几何与动效预算生成翻页动画。
 *
 * - `motion.reduced` 为 true：时长归 0，直接跳页，不补间；
 * - 否则时长取 `durationMedium`，弧度收平到 0（页面落定）。
 */
fun turnAnimFor(g: CurlGeometry, motion: SkinMotion): TurnAnim {
    val duration = if (motion.reduced) 0 else motion.durationMedium
    return TurnAnim(from = g.angle, to = 0f, durationMs = duration)
}
