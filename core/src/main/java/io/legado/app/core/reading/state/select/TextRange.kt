package io.legado.app.core.reading.state.select

/**
 * 章内半开选区区间：章序 + [start, end)。不可变纯数据。
 *
 * 〔字段口径〕
 * - chapterIndex：章节序号，0 起始。
 * - start / end：章内字符偏移，0 起始半开口径；end 等于章长表示站在章末边界。
 * - isValid：章序与两端均非负且 start ≤ end；任一不满足即非法，非法区间不参与扩选 / 菜单计算。
 * - 非法回落 [Companion.invalid]，不抛异常。
 */
data class TextRange(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
) {

    /** 结构合法：章序非负、两端非负、起点不越过终点。 */
    val isValid: Boolean
        get() = chapterIndex >= 0 && start >= 0 && end >= 0 && start <= end

    /** 合法且起点等于终点：空选区。 */
    val isEmpty: Boolean
        get() = isValid && start == end

    /** 选区字符数；非法区间记 0。 */
    val length: Int
        get() = if (isValid) end - start else 0

    /** 章内某字符是否落在半开区间内。 */
    fun contains(charIndex: Int): Boolean = isValid && charIndex in start until end

    companion object {

        /** 非法回落区间：全无效值；任何组装失败都回到此件。 */
        fun invalid(): TextRange = TextRange(-1, -1, -1)

        /**
         * 组装并归一化：章序 / 偏移为负 → 非法回落；起止交叉时自动交换为 lo ≤ hi。
         */
        fun of(chapter: Int, start: Int, end: Int): TextRange {
            if (chapter < 0 || start < 0 || end < 0) return invalid()
            val lo = minOf(start, end)
            val hi = maxOf(start, end)
            return TextRange(chapter, lo, hi)
        }
    }
}
