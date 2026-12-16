package io.legado.app.core.text.order

/**
 * 占位标签 / 词面的确定性字典序比较器（纯 JVM，不引 Locale、Collator 或字典资产）。
 *
 * 口径由 core 单测断言反推（见 `patch40-sort/排序与宽度专项-20261208.md` §1）：
 * - 天干占位标签 `甲 乙 丙 丁 戊 己 庚 辛 壬 癸` 按传统序数比较；
 * - 其余字符回落 UTF-16 码元序；逐字比较，公共前缀短者在前；
 * - 一侧为天干、另一侧不是时，天干侧在前（无反例用例，仅作确定性收口）。
 *
 * 边界：本件不做拼音 / 笔画 / 部首归并。真实中文词面的拼音序口径证据不足，
 * 未在本件实现，相关用例留待裁（见专项报告 §4）。
 */
object LabelOrder {

    /** 天干序数表：下标即传统次序。 */
    private val stems = "甲乙丙丁戊己庚辛壬癸"

    /** 天干序号；非天干返 null。 */
    private fun stemIndex(ch: Char): Int? = stems.indexOf(ch).takeIf { it >= 0 }

    /**
     * 逐字比较两个词面；null 按空串处理。
     *
     * @return 负数 / 0 / 正数，与 [Comparator.compare] 同向。
     */
    fun compare(a: String?, b: String?): Int {
        val sa = a ?: ""
        val sb = b ?: ""
        val max = minOf(sa.length, sb.length)
        for (i in 0 until max) {
            val ca = sa[i]
            val cb = sb[i]
            if (ca == cb) continue
            val ia = stemIndex(ca)
            val ib = stemIndex(cb)
            val cmp = when {
                ia != null && ib != null -> ia.compareTo(ib)
                ia != null -> -1
                ib != null -> 1
                else -> ca.compareTo(cb)
            }
            if (cmp != 0) return cmp
        }
        return sa.length.compareTo(sb.length)
    }
}
