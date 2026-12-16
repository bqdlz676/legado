package io.legado.app.core.text.layout.coordinate

/**
 * 半开字符区间：[start, end)，start 含首、end 不含尾；end 等于 start 为空区间。
 *
 * 起止颠倒时由 [of] 构造即换位并标 [swapped]，外部拿到的永远是 start ≤ end；
 * 区间算术（含 / 叠 / 并 / 空 / 长度）一律经 [SegmentTable] 算全局序，不按段内字序想当然。
 * 直接走主构造器不会换位，供反序列化等已保序场景使用。
 */
data class SpanRange(
    val start: Ordinal,
    val end: Ordinal,
    val swapped: Boolean = false,
) {

    /** 区间字数（全局序差）；空区间为 0，颠倒未换位时按差的绝对值计。 */
    fun length(table: SegmentTable): Int =
        (end.toGlobal(table) - start.toGlobal(table)).coerceAtLeast(0)

    /** 空区间：首字全局序不早于尾字全局序。 */
    fun isEmpty(table: SegmentTable): Boolean =
        start.toGlobal(table) >= end.toGlobal(table)

    /** 含首不含尾：point 落在 [start, end) 内为 true；越界钳制点一律不算命中。 */
    fun contains(point: Ordinal, table: SegmentTable): Boolean {
        val norm = point.normalized(table)
        if (norm.clamped) return false
        val g = norm.toGlobal(table)
        return start.toGlobal(table) <= g && g < end.toGlobal(table)
    }

    /** 半开重叠：两端相接（end == 对方 start）不算重叠。 */
    fun overlaps(other: SpanRange, table: SegmentTable): Boolean {
        val a0 = start.toGlobal(table)
        val a1 = end.toGlobal(table)
        val b0 = other.start.toGlobal(table)
        val b1 = other.end.toGlobal(table)
        return a0 < b1 && b0 < a1
    }

    /** 并集区间：按全局序取最左起点、最右终点；不要求两区间相接，是否可并由调用方先判重叠。 */
    fun merge(other: SpanRange, table: SegmentTable): SpanRange {
        val lo = if (start.toGlobal(table) <= other.start.toGlobal(table)) start else other.start
        val hi = if (end.toGlobal(table) >= other.end.toGlobal(table)) end else other.end
        return SpanRange(lo, hi)
    }

    companion object {

        /** 安全构造：起止颠倒自动换位并标 [swapped]；次序正常时原样保留。 */
        fun of(start: Ordinal, end: Ordinal): SpanRange {
            return if (start.compareTo(end) > 0) {
                SpanRange(end, start, swapped = true)
            } else {
                SpanRange(start, end)
            }
        }
    }
}
