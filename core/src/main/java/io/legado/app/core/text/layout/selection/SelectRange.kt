package io.legado.app.core.text.layout.selection

/**
 * 选区：半开区间 `[startOrdinal, endOrdinal)`，与 Kotlin 区间 `lo until hi` 同口径。
 *
 * 〔起止口径〕触点先后顺序不保证先左后右（反向拖选、竖排回拖都可能颠倒），
 * 存储保留原始起止，[normalize] 后再取 [lo] / [hi]；上层落位、划线、朗读高亮
 * 一律以归一化后的半开区间为准，禁止直接读原始起止。
 */
data class SelectRange(
    val startOrdinal: Int,
    val endOrdinal: Int,
) {
    /** 归一化后较小端（含）。 */
    val lo: Int get() = minOf(startOrdinal, endOrdinal)

    /** 归一化后较大端（不含）。 */
    val hi: Int get() = maxOf(startOrdinal, endOrdinal)

    /** 起止颠倒自动换位；原本有序则返回自身，不造新对象。 */
    fun normalize(): SelectRange =
        if (startOrdinal <= endOrdinal) this else SelectRange(endOrdinal, startOrdinal)

    /** 空选区：两端序号相等，半开区间不含任何字。 */
    val isEmpty: Boolean get() = lo == hi

    /**
     * 把当前选区向外覆盖到给定词的闭区间 `[wordFirst, wordLast]`。
     * 词区间为闭区间，并入选区时右端转半开 `wordLast + 1`；
     * 与现有选区取并集，不向内收缩已选内容。
     */
    fun expandToWord(wordFirst: Int, wordLast: Int): SelectRange {
        val n = normalize()
        return SelectRange(
            minOf(n.lo, wordFirst),
            maxOf(n.hi, wordLast + 1),
        )
    }

    /** 序号是否落在归一化半开区间内；空选区恒 false。 */
    fun contains(ordinal: Int): Boolean = !isEmpty && ordinal in lo until hi

    companion object {
        /** 零长选区占位：两端皆 0，调用方扩选前先判 [isEmpty]。 */
        val EMPTY: SelectRange = SelectRange(0, 0)
    }
}
