package io.legado.app.core.text.layout.vertical

/**
 * 竖排布局统计：列数、每列字数、注音越界缩排次数；供分页预算与质量留痕消费。
 *
 * 为什么归 core：统计口径是布局结果的纯汇总，不碰渲染；与布局件同包，字段口径随布局几何
 * 一起演进，避免另起一套计数规则。
 *
 * 〔一致性口径〕perColumnCharCount 按列号对齐，求和必须等于布局总字数；空文本时列数与各列
 * 字数均为 0，注音 clipped 次数为 0，不抛异常。
 */
data class VerticalStats(
    /** 实际有字的列数；空文本为 0。 */
    val columnCount: Int,
    /** 每列字数，下标即列号；末列可能不满容量。 */
    val perColumnCharCount: List<Int>,
    /** 发生过越界缩排的注音条数。 */
    val rubyClippedCount: Int,
    /** 布局总字数。 */
    val totalChars: Int,
) {

    /** 各列字数之和：与 [totalChars] 一致是统计自洽的硬校验点。 */
    val totalPerColumn: Int get() = perColumnCharCount.sum()

    companion object {

        /**
         * 汇总入口：遍历落位序列按列号累计，注音条数按 clipped 标记计数；
         * 布局为空时返回全零统计，不抛异常。
         */
        fun summarize(
            layout: VerticalLayout.VerticalLayoutResult,
            rubySlots: List<RubyPlacement.RubySlot>,
        ): VerticalStats {
            val perColumn = ArrayList<Int>()
            for (placed in layout.chars) {
                val column = placed.point.column
                while (perColumn.size <= column) {
                    perColumn += 0
                }
                perColumn[column] = perColumn[column] + 1
            }
            val clippedCount = rubySlots.count { it.clipped }
            return VerticalStats(
                columnCount = perColumn.size,
                perColumnCharCount = perColumn,
                rubyClippedCount = clippedCount,
                totalChars = layout.chars.size,
            )
        }
    }
}
