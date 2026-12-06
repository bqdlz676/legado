package io.legado.app.core.search.orchestra.view

/**
 * 一个高亮区间（半开 [start, end)，字符下标）。
 *
 * @param start 起始下标（含）
 * @param end 结束下标（不含）；[start] >= [end] 的区间视为非法，合并时丢弃
 */
data class Highlight(val start: Int, val end: Int)

/**
 * 高亮区间合并（纯函数）：按起点排序，重叠区间并成一个；首尾相接但不相交的区间保留分开。
 *
 * 〔口径〕区间先钳进 [0, textLength)；非法区间（start >= end）丢弃；重叠判定用半开语义
 * `next.start < current.end`，仅相接（`next.start == current.end`）不算重叠。
 *
 * 〔边界〕空输入返回空表；textLength < 0 按 0 处理；纯函数同参同果，不读 IO / 随机。
 */
object HitHighlight {

    fun merge(ranges: List<Highlight>, textLength: Int): List<Highlight> {
        val len = textLength.coerceAtLeast(0)
        val valid = ranges
            .map { it.start.coerceIn(0, len) to it.end.coerceIn(0, len) }
            .filter { (s, e) -> s < e }
            .map { (s, e) -> Highlight(s, e) }
            .sortedBy { it.start }

        val out = mutableListOf<Highlight>()
        for (range in valid) {
            val last = out.lastOrNull()
            if (last != null && range.start < last.end) {
                // 重叠：并入当前区间，终点取两者靠后者。
                out[out.lastIndex] = Highlight(last.start, maxOf(last.end, range.end))
            } else {
                out += range
            }
        }
        return out
    }
}
