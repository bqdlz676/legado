package io.legado.app.core.scrollletter.seal

import kotlin.math.maxOf
import kotlin.math.minOf

/**
 * 印章避让纯函数 · 按字数算预留宽度、判同行横向重叠（无状态、无随机）。
 * 为什么单列：避让宽度与重叠判定是「下移一行」决策的判据端口；门面只调用判据、不内联公式，
 * 便于单测对字数放大与贴边边界单独回源。
 */
object SealAvoidance {

    /**
     * 按落款字数算单枚印章的避让宽度。
     * 印面边长与「字数 × 字宽 + 双边留白」取大者：文字长于印面时按文字扩槽，
     * 印面大于文字时按印面落槽，保证落款文字不压印面。
     * @param label 落款文字；先 trim 再计字，纯空白按 0 字处理。
     * @param stampSizeCells 印章边长（格）。
     * @return 预留宽度（格，非负）。
     */
    fun reservedWidth(label: String, stampSizeCells: Float): Float {
        val chars = label.trim().length
        val textWidth = chars * SealConstants.CELLS_PER_CHAR + SealConstants.PADDING_CELLS * 2f
        return maxOf(stampSizeCells, textWidth)
    }

    /**
     * 同行两带是否横向重叠。
     * 区间相交即重叠；右缘减左缘之差在容差以内视为贴边，不算重叠（贴边允许并排）。
     * @param x1 第一带左缘（格）。
     * @param w1 第一带宽（格）。
     * @param x2 第二带左缘（格）。
     * @param w2 第二带宽（格）。
     */
    fun overlaps(x1: Float, w1: Float, x2: Float, w2: Float): Boolean {
        val left = maxOf(x1, x2)
        val right = minOf(x1 + w1, x2 + w2)
        return right - left > SealConstants.EPSILON
    }
}
