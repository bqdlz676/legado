package io.legado.app.core.compute.card.watermark.mark

import kotlin.math.max
import kotlin.math.min

/**
 * 为什么需要它：任何水印落卡前先占一个矩形位；锚点决定贴哪一角，安全边距防止贴到卡边被裁切，
 * 入参尺寸 / 位置越界时一律钳回画布内，而不是交给落图侧再兜底。坐标整数 px，原点左上，x 向右 y 向下。
 */
data class WatermarkBox(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val anchor: Anchor,
    val marginPx: Int,
) {
    /** 锚点角：矩形以该角贴近画布对应角。 */
    enum class Anchor { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    /** 右边 x 坐标（不含）。 */
    val rightPx: Int get() = x + width

    /** 底边 y 坐标（不含）。 */
    val bottomPx: Int get() = y + height

    companion object {
        /**
         * 按锚点与安全边距算占位，越界钳回画布内。
         * @param canvasWidthPx 画布宽（px，非正当量按 1 兜底）。
         * @param canvasHeightPx 画布高（px，非正当量按 1 兜底）。
         * @param desiredWidthPx 期望宽；超出可用宽时压到可用宽。
         * @param desiredHeightPx 期望高；超出可用高时压到可用高。
         * @param anchor 锚点角。
         * @param marginPx 四边安全边距；负数值钳 0，且不超过短边一半。
         */
        fun clamp(
            canvasWidthPx: Int,
            canvasHeightPx: Int,
            desiredWidthPx: Int,
            desiredHeightPx: Int,
            anchor: Anchor,
            marginPx: Int,
        ): WatermarkBox {
            val w = canvasWidthPx.coerceAtLeast(1)
            val h = canvasHeightPx.coerceAtLeast(1)
            val margin = marginPx.coerceAtLeast(0).coerceAtMost(min(w, h) / 2)
            val availableW = max(1, w - margin * 2)
            val availableH = max(1, h - margin * 2)
            val boxW = desiredWidthPx.coerceAtLeast(1).coerceAtMost(availableW)
            val boxH = desiredHeightPx.coerceAtLeast(1).coerceAtMost(availableH)
            var bx = when (anchor) {
                Anchor.TOP_LEFT, Anchor.BOTTOM_LEFT -> margin
                Anchor.TOP_RIGHT, Anchor.BOTTOM_RIGHT -> w - margin - boxW
            }
            var by = when (anchor) {
                Anchor.TOP_LEFT, Anchor.TOP_RIGHT -> margin
                Anchor.BOTTOM_LEFT, Anchor.BOTTOM_RIGHT -> h - margin - boxH
            }
            bx = bx.coerceIn(0, w - boxW)
            by = by.coerceIn(0, h - boxH)
            return WatermarkBox(bx, by, boxW, boxH, anchor, margin)
        }
    }
}
