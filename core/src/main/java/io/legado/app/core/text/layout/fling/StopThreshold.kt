package io.legado.app.core.text.layout.fling

import kotlin.math.abs

/**
 * 停靠速度阈值：判断衰减后的低速是否该真的停下。
 *
 * 〔为什么要停阈〕指数衰减渐近于 0 却永不到 0；不设阈值，页面会以肉眼难辨的幅度无限
 * 微动，持续占帧、耗电。速度绝对值落到阈值以下即判停，收口动画。
 */

/** 默认停靠速度阈值：阈值非正（或非有限）时回落到此值，防零阈值导致永不收口。 */
const val DEFAULT_FLOOR_SPEED: Double = 8.0

/**
 * 停靠判定回执。
 *
 * @property settled 速度绝对值低于阈值时为真：允许上层停帧。
 * @property clamped 阈值越出正值区间被钳到 [DEFAULT_FLOOR_SPEED] 时为真。
 * @property floorSpeed 实际生效的速度阈值。
 */
data class StopResult(
    val settled: Boolean,
    val clamped: Boolean,
    val floorSpeed: Double,
)

/**
 * 判定当前速度是否该停。
 *
 * @param speed 当前速度（带符号，取绝对值比较）。
 * @param floorSpeed 停靠速度下限；≤0 或非有限钳到 [DEFAULT_FLOOR_SPEED] 并标 [StopResult.clamped]。
 */
fun settled(speed: Double, floorSpeed: Double): StopResult {
    val floorClamped = !floorSpeed.isFinite() || floorSpeed <= 0.0
    val safeFloor = if (floorClamped) DEFAULT_FLOOR_SPEED else floorSpeed
    val safeSpeed = if (!speed.isFinite()) 0.0 else speed
    return StopResult(
        settled = abs(safeSpeed) < safeFloor,
        clamped = floorClamped,
        floorSpeed = safeFloor,
    )
}
