package io.legado.app.core.compute.card.watermark.tile

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 为什么需要它：整幅斜纹要在画布上排一份等距网格；行距 / 列距由画布对角线推算（对角越长铺得越疏），
 * 行列数向上取整保证铺满，末格右边 / 底边钳在画布内不越界。纯整数 px 网格，不持画布对象。
 */
data class LatticeCell(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    /** 右边界 px：左 x + 宽；只读派生，与兄弟矩形口径一致。 */
    val rightPx: Int get() = x + width

    /** 下边界 px：顶 y + 高；只读派生，与兄弟矩形口径一致。 */
    val bottomPx: Int get() = y + height
}

data class TileLattice(
    val columns: Int,
    val rows: Int,
    val pitchXPx: Int,
    val pitchYPx: Int,
    val cells: List<LatticeCell>,
)

object TileLattices {

    /** 对角线均分成多少格位：对角 ÷ 此数得基准行距列距。 */
    const val SPAN_DIVISOR: Int = 8

    /** 行距 / 列距下限（px）：避免极小画布把格子挤成一条线。 */
    const val MIN_PITCH_PX: Int = 16

    /**
     * 按画布尺寸铺网格。
     * @param canvasWidthPx 画布宽（px，非正当量按 1 兜底）。
     * @param canvasHeightPx 画布高（px，非正当量按 1 兜底）。
     */
    fun build(canvasWidthPx: Int, canvasHeightPx: Int): TileLattice {
        val w = canvasWidthPx.coerceAtLeast(1)
        val h = canvasHeightPx.coerceAtLeast(1)
        val diagonal = hypot(w.toDouble(), h.toDouble())
        val pitchX = max(MIN_PITCH_PX, ceil(diagonal / SPAN_DIVISOR).toInt())
        val pitchY = pitchX
        val columns = ceil(w.toDouble() / pitchX).toInt().coerceAtLeast(1)
        val rows = ceil(h.toDouble() / pitchY).toInt().coerceAtLeast(1)
        val cells = ArrayList<LatticeCell>(columns * rows)
        for (row in 0 until rows) {
            for (col in 0 until columns) {
                val cx = col * pitchX
                val cy = row * pitchY
                val cw = min(pitchX, w - cx)
                val ch = min(pitchY, h - cy)
                if (cw > 0 && ch > 0) cells.add(LatticeCell(cx, cy, cw, ch))
            }
        }
        return TileLattice(columns, rows, pitchX, pitchY, cells)
    }
}
