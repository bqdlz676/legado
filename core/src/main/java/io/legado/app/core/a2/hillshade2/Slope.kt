package io.legado.app.core.a2.hillshade2

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.toDegrees

/**
 * 一格坡度与坡向的只读结果。
 *
 * @param gradient 梯度模长（相邻高差合成）；非法时归 0
 * @param aspect 坡向方位角，度，归一到 0..360；平地记 0
 * @param flat 梯度近似 0 的平地标记
 * @param invalid 任一邻高非有限值时为 true，结果归 0
 */
data class SlopeResult(
    val gradient: Double,
    val aspect: Double,
    val flat: Boolean,
    val invalid: Boolean,
) {

    companion object {
        /** 空兜底：梯度坡向归零、非法置位，避免上层对 null 结果拆字段。 */
        val Empty: SlopeResult = SlopeResult(0.0, 0.0, flat = true, invalid = true)
    }
}

/**
 * 坡度坡向计算器：由左右、上下相邻高差求二维梯度。
 *
 * 为什么平地坡向记 0：梯度为零时坡向本无定义，强行给角度会让光照层按一个
 * 不存在的朝向打光；记 0 并标 flat，由光照层按水平面处理。
 */
object Slope {

    private const val EPS: Double = 1e-9

    /**
     * 由四邻高程算梯度。
     *
     * @param left 左侧格高程
     * @param right 右侧格高程
     * @param up 上方格高程
     * @param down 下方格高程
     * 任一邻高非有限值判 invalid，梯度与坡向归 0。
     */
    fun compute(left: Double, right: Double, up: Double, down: Double): SlopeResult {
        if (!left.isFinite() || !right.isFinite() || !up.isFinite() || !down.isFinite()) {
            return SlopeResult.Empty
        }
        val gx = right - left
        val gy = down - up
        val gradient = hypot(gx, gy)
        if (gradient <= EPS) {
            return SlopeResult(gradient = 0.0, aspect = 0.0, flat = true, invalid = false)
        }
        var aspect = toDegrees(atan2(gy, gx))
        if (aspect < 0.0) aspect += 360.0
        if (aspect >= 360.0) aspect -= 360.0
        return SlopeResult(
            gradient = gradient,
            aspect = aspect,
            flat = false,
            invalid = false,
        )
    }

    /** 供光照层判断高差是否可忽略；抽成常量避免各处自写阈值。 */
    fun isFlat(gradient: Double): Boolean = abs(gradient) <= EPS
}
