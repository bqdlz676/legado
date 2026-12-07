package io.legado.app.core.compute.card.watermark.tile

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

/**
 * 为什么需要它：斜纹只给 30 / 45 / 60 三档固定角，不做任意角度（任意角要重新铺格预算）；
 * 按画布长宽比先算对角倾角，再挑最贴近的固定档。纯角度计算，不碰 Canvas 旋转矩阵。
 */
data class RotationAngle(val degrees: Int)

object TileRotates {

    /** 可选固定档（度）；档位封闭，调用方不能自造角度。 */
    val BUCKETS: List<Int> = listOf(30, 45, 60)

    /** 弧度 → 角度换算系数（对齐 GlobeProjection.RAD2DEG）。 */
    const val RAD2DEG: Double = 180.0 / PI

    /**
     * 挑最贴近长宽比对角倾角的档。
     * @param canvasWidthPx 画布宽（px，非正当量按 1 兜底）。
     * @param canvasHeightPx 画布高（px，非正当量按 1 兜底）。
     */
    fun pick(canvasWidthPx: Int, canvasHeightPx: Int): RotationAngle {
        val w = canvasWidthPx.coerceAtLeast(1).toDouble()
        val h = canvasHeightPx.coerceAtLeast(1).toDouble()
        val diagonalDeg = atan2(h, w) * RAD2DEG
        val nearest = BUCKETS.minByOrNull { abs(it - diagonalDeg) } ?: 45
        return RotationAngle(nearest)
    }
}
