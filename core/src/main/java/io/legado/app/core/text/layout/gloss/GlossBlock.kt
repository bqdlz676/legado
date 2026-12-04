package io.legado.app.core.text.layout.gloss

/**
 * 注疏块：一段可独立级联、跨页续标的注疏文本区间。
 *
 * 为什么区间与行数随块走：级联按区间嵌套判父子，续标按区间跨断点判跨页，孤块按行数
 * 判可注入性；三件事都不能事后从展示串反推，故输入时一次性带齐。
 *
 * @property level 请求层级（1..3 的钳制归 [GlossLevel]；本件只留原值供级联裁决）。
 * @property charStart 区间起点（字符下标，含）。
 * @property charEnd 区间终点（字符下标，不含）。
 * @property lines 块内排版行数；<=0 视为坏块。
 */
data class GlossBlock(
    val level: Int,
    val charStart: Int,
    val charEnd: Int,
    val lines: Int,
) {
    /** 坏块：区间倒挂（charEnd <= charStart）或行数非正；坏块不进级联父子链与续标。 */
    val invalid: Boolean = charEnd <= charStart || lines <= 0

    /**
     * 是否孤块：有效块行数少于可注入最小行数。
     *
     * @param minLines 可注入最小行数（默认 [DEFAULT_MIN_LINES]）；注疏区要留分隔线与上下
     *   留白，单行块撑不起注疏位，须上层回并到相邻注或抬到正文夹注。
     */
    fun isOrphan(minLines: Int = DEFAULT_MIN_LINES): Boolean =
        !invalid && lines < minLines

    companion object {
        const val DEFAULT_MIN_LINES = 2
    }
}
