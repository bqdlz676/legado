package io.legado.app.core.text.layout.overlay

import kotlin.math.max
import kotlin.math.min

/**
 * 叠放盒：一个标注 / 正文片段在版面上的矩形占位与所属层。
 *
 * 〔口径〕盒只记几何与层，不画、不绑字身；分层与让位结果由 [Stack] / [Yield] 消费。
 * 空盒（[invalid]）不参与叠放，但保留在输入清单里供统计留痕，不在本层静默剔除。
 *
 * @property layer 所属层。
 * @property x 左上 x；非有限值时整盒判 invalid。
 * @property y 左上 y；非有限值时整盒判 invalid。
 * @property w 宽；负值钳 0 并标 [clamped]，≤0 判 invalid。
 * @property h 高；负值钳 0 并标 [clamped]，≤0 判 invalid。
 * @property invalid 空盒 / 坏盒：不参与叠放。
 * @property assumed 层位为兜底推定（来自未知层解析）。
 * @property clamped 宽高由负值钳到 0。
 */
data class Box(
    val layer: Layer,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val invalid: Boolean = false,
    val assumed: Boolean = false,
    val clamped: Boolean = false,
) {

    /** 右沿 x（不含）。 */
    val right: Float get() = x + w

    /** 底沿 y（不含）。 */
    val bottom: Float get() = y + h

    /** 盒面积；空盒记 0。 */
    val area: Float get() = if (invalid) 0f else w * h

    /** 是否空盒：坏盒或宽高不足一像素占位。 */
    val isEmpty: Boolean get() = invalid || w <= 0f || h <= 0f

    /**
     * 与另一盒的交叠面积；不相交或任一盒为空记 0。
     *
     * 〔为什么用半开区间〕右沿 / 底沿不含，贴边相接交叠为 0，避免共线被误判成压住。
     */
    fun intersectArea(other: Box): Float {
        if (isEmpty || other.isEmpty) return 0f
        val ix = min(right, other.right) - max(x, other.x)
        val iy = min(bottom, other.bottom) - max(y, other.y)
        if (ix <= 0f || iy <= 0f) return 0f
        return ix * iy
    }

    /** 是否完整包含另一盒（边界相接算包含）；空盒不包含任何盒。 */
    fun contains(other: Box): Boolean {
        if (isEmpty || other.isEmpty) return false
        return other.x >= x && other.y >= y && other.right <= right && other.bottom <= bottom
    }

    /**
     * 与另一盒的交集矩形；不相交或交集为空返回 null。
     *
     * @param layer 交集盒归属层（让位裁切时由调用方指定）。
     */
    fun intersection(other: Box, layer: Layer = this.layer): Box? {
        if (isEmpty || other.isEmpty) return null
        val ix = max(x, other.x)
        val iy = max(y, other.y)
        val iw = min(right, other.right) - ix
        val ih = min(bottom, other.bottom) - iy
        if (iw <= 0f || ih <= 0f) return null
        return Box(layer = layer, x = ix, y = iy, w = iw, h = ih)
    }

    companion object {

        /**
         * 按原始几何构建盒并做合法性裁决。
         *
         * 裁决次序：先查坐标有限性，再钳负宽高，最后判空盒；任一坏因都置 [invalid]，
         * 但 [clamped] / [assumed] 作为独立原因留痕，便于统计区分「坏数据」与「被钳制」。
         *
         * @param layer 已解析层。
         * @param x 原始左上 x。
         * @param y 原始左上 y。
         * @param w 原始宽。
         * @param h 原始高。
         * @param assumed 层位是否兜底推定。
         */
        fun create(
            layer: Layer,
            x: Float,
            y: Float,
            w: Float,
            h: Float,
            assumed: Boolean = false,
        ): Box {
            val finite = x.isFinite() && y.isFinite() && w.isFinite() && h.isFinite()
            if (!finite) {
                return Box(layer, x = 0f, y = 0f, w = 0f, h = 0f, invalid = true, assumed = assumed)
            }
            val negative = w < 0f || h < 0f
            val cw = if (w < 0f) 0f else w
            val ch = if (h < 0f) 0f else h
            val invalid = cw <= 0f || ch <= 0f
            return Box(
                layer = layer, x = x, y = y, w = cw, h = ch,
                invalid = invalid, assumed = assumed, clamped = negative,
            )
        }
    }
}
