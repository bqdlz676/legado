package io.legado.app.core.a2.select2

/**
 * 一次文本区间选择的归一化回执。
 *
 * 为什么把归一化结果落成回执而不是直接改入参：选择手势来自触摸层，起终点可能越界、
 * 可能颠倒；归一化必须留痕——哪一端被钳过、是否交换过，上层画高亮与统计计数都要
 * 依据这些标记，不能静默吞掉。
 *
 * @param start 归一化后的半开区间起点（含）
 * @param end 归一化后的半开区间终点（不含）
 * @param clamped 任一端曾越界并被钳回 [0, length]
 * @param swapped 起点大于终点，已交换为正序
 * @param empty 文本长度为 0，区间退化为空
 */
data class RangeResult(
    val start: Int,
    val end: Int,
    val clamped: Boolean,
    val swapped: Boolean,
    val empty: Boolean,
) {
    /** 选区长度：半开区间右端减左端；空区间为 0，不出现负长。 */
    val length: Int get() = if (end > start) end - start else 0
}

/**
 * 文本区间选择：起终点越界钳回标 clamped，起大于止交换标 swapped。
 *
 * 为什么用半开区间 [start, end)：与字符串下标切片口径一致，长度 = end - start，
 * 空区间就是 start == end，避免闭区间在端点上反复 ±1。
 */
object RangeSelector {

    /**
     * 归一化一次选择。
     *
     * @param start 手势报来的起点，可能越界或大于终点
     * @param end 手势报来的终点，可能越界
     * @param length 文本全长；合法区间端点落在 [0, length]
     */
    fun select(start: Int, end: Int, length: Int): RangeResult {
        if (length <= 0) {
            return RangeResult(0, 0, clamped = true, swapped = false, empty = true)
        }

        var clamped = false
        var s = start
        var e = end
        if (s < 0 || s > length) {
            s = clamp(s, 0, length)
            clamped = true
        }
        if (e < 0 || e > length) {
            e = clamp(e, 0, length)
            clamped = true
        }

        var swapped = false
        if (s > e) {
            val t = s
            s = e
            e = t
            swapped = true
        }
        return RangeResult(s, e, clamped, swapped, empty = false)
    }

    /** 端点钳到 [lo, hi]；手写而非引 coerceIn，避免包归属在不同工具链下歧义。 */
    private fun clamp(v: Int, lo: Int, hi: Int): Int =
        if (v < lo) lo else if (v > hi) hi else v
}
