package io.legado.app.core.text.layout.baseline

/**
 * 字体盒：西文字形在字号盒内的度量（px，垂直方向以基线以上为正）。
 *
 * 口径：[ascent] 为基线以上伸部，[descent] 为基线以下降部，[xHeight] 为西文 x 字身高度，
 * [capHeight] 为大写字母高度；自然行高 = 伸部 + 降部。为什么要四档：汉字对齐视觉中线要参考
 * xHeight / capHeight，行高必须同时容纳伸部与降部，只拿字号一个数会裁掉 g、p 的降部尾巴。
 *
 * 边界：任一档 ≤0 视为度量缺损，[invalid] 置真，原始值原样保留供诊断，不补造；
 * 有效盒 [ascent] 小于 [capHeight] 说明度量表把伸部压得比大写高度还矮，钳到 capHeight 并标 [clamped]。
 */
data class FontBox(
    val ascent: Float,
    val descent: Float,
    val xHeight: Float,
    val capHeight: Float,
    val invalid: Boolean = false,
    val clamped: Boolean = false,
) {

    /** 自然行高 = 伸部 + 降部；无效盒记 0，交上层走兜底字体，不拿缺损度量排字。 */
    val lineHeightNatural: Float
        get() = if (invalid) 0f else ascent + descent

    companion object {

        /** 归一入口：无效盒不修复只留痕；有效盒按 capHeight 钳 ascent。 */
        fun of(ascent: Float, descent: Float, xHeight: Float, capHeight: Float): FontBox {
            val invalid = ascent <= 0f || descent <= 0f || xHeight <= 0f || capHeight <= 0f
            if (invalid) {
                return FontBox(ascent, descent, xHeight, capHeight, invalid = true, clamped = false)
            }
            val clamped = ascent < capHeight
            val effAscent = if (clamped) capHeight else ascent
            return FontBox(effAscent, descent, xHeight, capHeight, invalid = false, clamped = clamped)
        }
    }
}
