package io.legado.app.core.graph.settle.force

import kotlin.math.hypot

/**
 * 钳步结果（不可变）。
 * @param dx 钳后位移 x 分量。
 * @param dy 钳后位移 y 分量。
 * @param clamped 是否触发过上限钳制；未触发时 [dx]/[dy] 即原始位移。
 * @param originalLength 钳前位移长度；NaN 入参记 0f。
 */
data class ClampedStep(
    val dx: Float,
    val dy: Float,
    val clamped: Boolean,
    val originalLength: Float,
)

/**
 * 单步位移钳上限（防爆纯函数）。
 *
 * 为什么必须有钳制：力迭代在近距离可能把单步位移推得过大，节点一步跨出布局域；
 * 钳制按等比缩放保方向，不另加随机抖动，保证同输入同输出、可回测。
 */
object DisplacementClamp {

    /** 默认单步上限：一帧内节点位移不超过此值；调用方可按画布尺度覆盖。 */
    internal const val DEFAULT_MAX_STEP = 16f

    /**
     * 把单步位移钳到 [maxStep] 长度以内。
     *
     * 边界口径：
     * - 位移分量为 NaN → 零步（不传播 NaN）；
     * - [maxStep] <= 0 回落默认上限；上限是长度阈值，不按分量各自裁切，避免方向畸变；
     * - 零向量原样返回，clamped = false；
     * - 超限时等比缩到上限长度，原长度记入 [ClampedStep.originalLength] 供上层画像。
     */
    fun clamp(dx: Float, dy: Float, maxStep: Float = DEFAULT_MAX_STEP): ClampedStep {
        if (dx.isNaN() || dy.isNaN()) return ClampedStep(0f, 0f, false, 0f)
        val safeMax = if (maxStep <= 0f || maxStep.isNaN()) DEFAULT_MAX_STEP else maxStep
        val length = hypot(dx, dy)
        if (length == 0f) return ClampedStep(0f, 0f, false, 0f)
        if (length <= safeMax) return ClampedStep(dx, dy, false, length)
        val scale = safeMax / length
        return ClampedStep(dx * scale, dy * scale, true, length)
    }
}
