package io.legado.app.core.fontsubset.slice

/**
 * 区间越界钳制：把候选区间收进 Unicode 合法域，并处理写反边界（纯 JVM）。
 *
 * 〔规则〕
 *  - 端点越界（< 0 或 > U+10FFFF）钳到域边界并留痕；不在层内伪造默认区间。
 *  - 钳制只动数值边界；"区间为空 / 无命中" 的业务留痕归 [SlicePlanner]。
 *  - start > end 视为配置写反，交换后再夹并标 [ClampedRange.swapped]，避免倒置区间整段空切。
 */
object SliceClamp {

    /**
     * 钳制回执（不可变）。
     *
     * @property low 夹后下界（含）。@property high 夹后上界（含）。
     * @property clippedLow 原起点是否越界被钳过。@property clippedHigh 原终点是否越界被钳过。
     * @property swapped 入参边界是否写反、已自动交换并留痕。
     */
    data class ClampedRange(
        val low: Int,
        val high: Int,
        val clippedLow: Boolean,
        val clippedHigh: Boolean,
        val swapped: Boolean,
    )

    /** 对候选区间做域内钳制；返回夹后区间与双向钳制 / 交换留痕。 */
    fun clamp(start: Int, end: Int): ClampedRange {
        val clippedLow = start < SliceRange.MIN || start > SliceRange.MAX
        val clippedHigh = end < SliceRange.MIN || end > SliceRange.MAX
        var lo = start.coerceIn(SliceRange.MIN, SliceRange.MAX)
        var hi = end.coerceIn(SliceRange.MIN, SliceRange.MAX)
        var swapped = false
        if (lo > hi) {
            val t = lo
            lo = hi
            hi = t
            swapped = true
        }
        return ClampedRange(lo, hi, clippedLow, clippedHigh, swapped)
    }
}
