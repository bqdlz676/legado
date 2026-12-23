package io.legado.app.ui2.page.curl

import kotlin.math.abs

/**
 * 翻页裁决阈值：拖拽距离（px）与甩动速度（px/事件）任一达标即判翻页，防误触。
 * 纯数值，零 Compose 依赖，可单测。
 */
data class TurnThreshold(
    val distance: Float,
    val velocity: Float,
)

/**
 * 是否裁决为翻页：距离 ≥ [TurnThreshold.distance]，或速度绝对值 ≥ [TurnThreshold.velocity]，任一成立即翻。
 *
 * - 速度取绝对值：反向甩动同样算有效翻页意图。
 * - 某一阈值 ≤0 时该维度不参与裁决（距离阈值 0 表示不看距离，只看速度）。
 * - 双维度都不达标返回 false，松手回弹，不翻页。
 */
fun decided(distance: Float, velocity: Float, t: TurnThreshold): Boolean {
    if (t.distance > 0f && distance >= t.distance) return true
    if (t.velocity > 0f && abs(velocity) >= t.velocity) return true
    return false
}
