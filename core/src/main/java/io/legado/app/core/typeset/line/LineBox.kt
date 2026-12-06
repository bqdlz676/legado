package io.legado.app.core.typeset.line

/**
 * 行内片段：起点 [start]、宽度 [width]、是否行首 [isLineHead]、是否行尾 [isLineTail]。
 * 宽度与起点同口径；片段不可变，纯数值载体，不持布局状态。
 */
data class LineBox(
    val start: Int,
    val width: Float,
    val isLineHead: Boolean,
    val isLineTail: Boolean,
) {
    /** 既非行首也非行尾：行内中段片段。 */
    val isMiddle: Boolean get() = !isLineHead && !isLineTail

    companion object {
        /** 行首片段。 */
        fun head(start: Int, width: Float): LineBox = LineBox(start, width, true, false)

        /** 行尾片段。 */
        fun tail(start: Int, width: Float): LineBox = LineBox(start, width, false, true)

        /** 行内中段片段。 */
        fun middle(start: Int, width: Float): LineBox = LineBox(start, width, false, false)

        /** 独占一行的片段：首尾标记同时为真。 */
        fun single(start: Int, width: Float): LineBox = LineBox(start, width, true, true)
    }
}
