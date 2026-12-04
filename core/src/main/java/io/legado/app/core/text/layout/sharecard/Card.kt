package io.legado.app.core.text.layout.sharecard

/**
 * 摘录分享卡规格（几何版式，不算字体渲染、不生成图片）。
 *
 * 口径：
 *  - 任一项 ≤0 → [invalid]：五项全部回落默认（宽 [DEFAULT_WIDTH_PX]、上下边距
 *    [DEFAULT_PADDING_PX]、正文字号 [DEFAULT_QUOTE_SIZE_PX]、正文行高 [DEFAULT_LINE_HEIGHT_PX]、
 *    左右页边 [DEFAULT_H_MARGIN_PX]），并标 [assumed]；不逐项各猜默认值，避免五项口径打架。
 *  - 解析后卡宽 < 2×左右页边 + 一个字宽 → [invalid] 标 [tooNarrow]：版心一列字都放不下，
 *    卡片无意义，不静默压字号硬排。
 * 本件只收规格与留痕；折行、盒高、落款 / 码位归 [Line] / [Trim] / [Layout]。
 */
data class Card(
    val widthPx: Int,
    val paddingPx: Int,
    val quoteSizePx: Int,
    val lineHeightPx: Int,
    val hMarginPx: Int,
    val invalid: Boolean = false,
    val assumed: Boolean = false,
    val tooNarrow: Boolean = false,
) {
    companion object {
        /** 默认卡宽：兜底档位，调用方未给有效宽时使用。 */
        const val DEFAULT_WIDTH_PX: Int = 1080

        /** 默认上下单边边距：出处行 / 落款行与卡片上下缘的气口。 */
        const val DEFAULT_PADDING_PX: Int = 72

        /** 默认正文字号：一字身宽按一个字号计（逐字折行模型）。 */
        const val DEFAULT_QUOTE_SIZE_PX: Int = 40

        /** 默认正文行高：行距与字号分离，便于版式只调行高不动字号。 */
        const val DEFAULT_LINE_HEIGHT_PX: Int = 64

        /** 默认左右单边页边：版心宽 = 卡宽 − 2 × 该值。 */
        const val DEFAULT_H_MARGIN_PX: Int = 48

        /**
         * 规格构造入口：先校五项正负 → 任一非正整体回落默认并标 [assumed]；再校窄档。
         * 同输入两次构造结果一致，不抛运行时异常。
         */
        fun create(
            widthPx: Int,
            paddingPx: Int,
            quoteSizePx: Int,
            lineHeightPx: Int,
            hMarginPx: Int,
        ): Card {
            val nonPositive = listOf(widthPx, paddingPx, quoteSizePx, lineHeightPx, hMarginPx)
                .any { it <= 0 }
            val w = if (nonPositive) DEFAULT_WIDTH_PX else widthPx
            val p = if (nonPositive) DEFAULT_PADDING_PX else paddingPx
            val q = if (nonPositive) DEFAULT_QUOTE_SIZE_PX else quoteSizePx
            val lh = if (nonPositive) DEFAULT_LINE_HEIGHT_PX else lineHeightPx
            val hm = if (nonPositive) DEFAULT_H_MARGIN_PX else hMarginPx

            // 窄档判据用解析后的值：一页边距 + 一个字宽都摆不下，正文一列都成不了行。
            val tooNarrow = w < 2 * hm + q
            return Card(
                widthPx = w,
                paddingPx = p,
                quoteSizePx = q,
                lineHeightPx = lh,
                hMarginPx = hm,
                invalid = nonPositive || tooNarrow,
                assumed = nonPositive,
                tooNarrow = tooNarrow,
            )
        }
    }

    /** 版心宽：卡宽扣左右页边；[tooNarrow] 下为非正值，调用方不得拿它折行。 */
    val contentWidthPx: Int
        get() = widthPx - 2 * hMarginPx
}
