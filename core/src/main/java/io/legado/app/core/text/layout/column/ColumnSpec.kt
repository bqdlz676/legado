package io.legado.app.core.text.layout.column

/**
 * 分栏规格（不可变纯数据）：请求栏数、栏间距、版心宽与书写方向，以及钳制后的
 * 实际栏数、基础栏宽与除不尽余量。本件只算尺寸，不落矩形、不判横竖方位。
 *
 * 〔钳制口径〕栏数 <1 钳到 1，栏间距 <0 钳到 0；版心宽为负一并钳到 0（坏数据兜底，
 * 不让负宽进入除法）。任一被钳即置 [clamped]，留痕供统计层辨认「申请值被收」，
 * 钳后值不回写用户偏好。
 *
 * @property count 钳制后实际栏数（≥1）。
 * @property gutterPx 钳制后栏间距（≥0，px）。
 * @property contentWidthPx 版心宽（≥0，px）。
 * @property vertical 是否竖排；模式只存痕，栏序翻转归 [ColumnOrder]，本件不翻方位。
 * @property clamped 计数 / 间距 / 版心宽任一被钳制过。
 * @property columnWidthPx 基础栏宽（px，整数除法向下取整）。
 * @property remainderPx 除不尽余量（px），落在 0..count−1；并入首栏或末栏由上层定。
 */
data class ColumnSpec(
    val count: Int,
    val gutterPx: Int,
    val contentWidthPx: Int,
    val vertical: Boolean,
    val clamped: Boolean,
    val columnWidthPx: Int,
    val remainderPx: Int,
) {

    companion object {

        /**
         * 由请求值拼规格：先钳制计数 / 间距 / 版心宽，再按
         * 「栏位总宽 = 版心宽 − 间距×(count−1)」推基础栏宽与余量。
         * 栏位总宽被间距吃光时按 0 落，不吐负栏宽、不除零。
         */
        fun of(
            count: Int,
            gutterPx: Int,
            contentWidthPx: Int,
            vertical: Boolean,
        ): ColumnSpec {
            val safeCount = count.coerceAtLeast(1)
            val safeGutter = gutterPx.coerceAtLeast(0)
            val safeContent = contentWidthPx.coerceAtLeast(0)
            val clamped = count < 1 || gutterPx < 0 || contentWidthPx < 0

            val columnTotal = (safeContent - safeGutter * (safeCount - 1)).coerceAtLeast(0)
            val base = columnTotal / safeCount
            val remainder = columnTotal - base * safeCount

            return ColumnSpec(
                count = safeCount,
                gutterPx = safeGutter,
                contentWidthPx = safeContent,
                vertical = vertical,
                clamped = clamped,
                columnWidthPx = base,
                remainderPx = remainder,
            )
        }
    }
}
