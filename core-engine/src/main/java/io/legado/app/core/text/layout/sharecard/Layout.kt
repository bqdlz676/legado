package io.legado.app.core.text.layout.sharecard

/**
 * 摘录分享卡版式排布快照（不可变；只出盒模型数值，不出坐标绘制、不出位图）。
 *
 * 纵向堆叠：上边距 → 出处行（书名 · 章名）→ 间隙 → 正文摘录行 × 行数 → 间隙 → 落款行与
 * 二维码位 → 下边距。码位为落款右侧正方形，边长 = 2.5 个字宽。
 *
 * 两条留痕规则：
 *  - 正文不足 [MIN_BODY_LINES] 行时按 [MIN_BODY_LINES] 行算正文区高，标 [minHeight]：
 *    摘一句短诗若按实际一行排，卡片会塌成一条缝。
 *  - 落款 / 码位块若超出底部预留槽位（下间隙 + 下边距），标 [overlap] 并把卡高抬到刚好容纳，
 *    不允许压住正文；不侵入标 [clear]。
 */
data class LayoutResult(
    val card: Card,
    val bodyLines: List<String>,
    val bodyLineCount: Int,
    val sourceLineHeightPx: Int,
    val footerLineHeightPx: Int,
    val qrSidePx: Int,
    val gapPx: Int,
    val bodyBlockHeightPx: Int,
    val cardHeightPx: Int,
    val minHeight: Boolean,
    val clear: Boolean,
    val overlap: Boolean,
)

/**
 * 版式排布纯算法：给定 [Card] 规格与折行表，算正文区高、落款 / 码位块高、卡高与侵入留痕。
 */
object Layout {

    /** 正文最少行数：短摘录按此行数撑正文区，避免卡片塌成缝。 */
    const val MIN_BODY_LINES: Int = 3

    /** 间隙行距比分子：块间间隙 = 行高 × 该比 / 分母（半行气口）。 */
    private const val GAP_RATIO_NUM: Int = 1

    /** 间隙行距比分母：与 [GAP_RATIO_NUM] 配成 1/2 行高。 */
    private const val GAP_RATIO_DEN: Int = 2

    /** 二维码边长系数分子：边长 = 字宽 × 5 / 2（2.5 个字宽）。 */
    private const val QR_SIDE_RATIO_NUM: Int = 5

    /** 二维码边长系数分母：与 [QR_SIDE_RATIO_NUM] 配对。 */
    private const val QR_SIDE_RATIO_DEN: Int = 2

    /**
     * 排布入口。
     *
     * @param spec 卡规格（来自 [Card.create]）。
     * @param lines 正文折行表（来自 [Line.lines]，截断后口径）。
     */
    fun layout(spec: Card, lines: List<String>): LayoutResult {
        val sourceSlot = spec.lineHeightPx
        val footerSlot = spec.lineHeightPx
        val gapPx = spec.lineHeightPx * GAP_RATIO_NUM / GAP_RATIO_DEN
        val qrSidePx = spec.quoteSizePx * QR_SIDE_RATIO_NUM / QR_SIDE_RATIO_DEN

        val minHeight = lines.size < MIN_BODY_LINES
        val bodyLineCount = maxOf(lines.size, MIN_BODY_LINES)
        val bodyBlockHeightPx = spec.lineHeightPx * bodyLineCount

        // 落款 / 码位块取落款行与码位边长的大者；底部预留槽位 = 下间隙 + 下边距。
        val footerBlockHeightPx = maxOf(footerSlot, qrSidePx)
        val reservedFooterPx = gapPx + spec.paddingPx
        val overlap = footerBlockHeightPx > reservedFooterPx
        val clear = !overlap

        // 名义卡高按规格公式堆叠；侵入时只补差额，把落款 / 码位抬进新增高度，正文区不动。
        val nominalHeight = spec.paddingPx + sourceSlot + gapPx + bodyBlockHeightPx + gapPx + spec.paddingPx
        val deficit = if (overlap) footerBlockHeightPx - reservedFooterPx else 0
        val cardHeightPx = nominalHeight + deficit

        return LayoutResult(
            card = spec,
            bodyLines = lines,
            bodyLineCount = bodyLineCount,
            sourceLineHeightPx = sourceSlot,
            footerLineHeightPx = footerSlot,
            qrSidePx = qrSidePx,
            gapPx = gapPx,
            bodyBlockHeightPx = bodyBlockHeightPx,
            cardHeightPx = cardHeightPx,
            minHeight = minHeight,
            clear = clear,
            overlap = overlap,
        )
    }
}
