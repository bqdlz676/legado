package io.legado.app.core.text.layout.style

/**
 * 排版度量基准：解析器不自己猜字号字宽，由上层按当前主题字体传入。
 *
 * @param fontSizePx 当前字号像素值；行高、间距、字间隙都以它为折算基数。
 * @param charWidthPx 单字宽像素值；缩进按字数 × 字宽折成像素。
 */
data class StyleMetrics(
    val fontSizePx: Float,
    val charWidthPx: Float,
)

/**
 * 生效样式折算后的实数值：缩进/行高/间距全部落到排版层可直接消费的像素口径。
 *
 * @param clamped 被合法性钳制过的字段；钳制只兜底排版可行性，不回写原始记账值。
 */
data class ResolvedStyle(
    val firstLineIndentPx: Float,
    val leftIndentPx: Float,
    val rightIndentPx: Float,
    val lineHeightPx: Float,
    val letterGapPx: Float,
    val align: ParagraphAlign,
    val fontSizePx: Float,
    val spaceBeforePx: Float,
    val spaceAfterPx: Float,
    val clamped: Set<StyleField>,
) {
    /** 段前 + 段后竖向间距合计；分页留白与相邻段间距对账用。 */
    val totalVerticalSpacingPx: Float get() = spaceBeforePx + spaceAfterPx
}

/**
 * 生效样式解析器：把层叠结果折算成排版实数值，并做合法性钳制。
 */
object StyleResolver {

    /** 行距下限：行高不得小于字号本身，否则字被叠成一条。 */
    private const val MIN_LINE_GAP = 1f

    /**
     * 折算入口。
     *
     * 〔口径〕缩进 = 字数 × 单字宽；行高 = 字号 × 行距；段间距 = 字号 × 间距倍数；
     * 负缩进钳 0 并标 [StyleField.LEFT_INDENT] 等字段；行距 <1 钳 1 并标
     * [StyleField.LINE_GAP]；未提供的字段回落默认值（顶格、行距 1、左对齐、字号 1 倍）。
     */
    fun resolve(cascaded: CascadedStyle, metrics: StyleMetrics): ResolvedStyle {
        val style = cascaded.style
        val clamped = mutableSetOf<StyleField>()

        fun indentPx(raw: Float?, field: StyleField): Float {
            val chars = raw ?: 0f
            if (chars < 0f) {
                clamped.add(field)
                return 0f
            }
            return chars * metrics.charWidthPx
        }

        val rawLineGap = style.lineGap ?: 1f
        val lineGap = if (rawLineGap < MIN_LINE_GAP) {
            clamped.add(StyleField.LINE_GAP)
            MIN_LINE_GAP
        } else {
            rawLineGap
        }

        fun spacingPx(raw: Float?, field: StyleField): Float {
            val value = raw ?: 0f
            if (value < 0f) {
                clamped.add(field)
                return 0f
            }
            return value * metrics.fontSizePx
        }

        return ResolvedStyle(
            firstLineIndentPx = indentPx(style.firstLineIndent, StyleField.FIRST_LINE_INDENT),
            leftIndentPx = indentPx(style.leftIndent, StyleField.LEFT_INDENT),
            rightIndentPx = indentPx(style.rightIndent, StyleField.RIGHT_INDENT),
            lineHeightPx = metrics.fontSizePx * lineGap,
            letterGapPx = metrics.fontSizePx * (style.letterGap ?: 0f),
            align = style.align ?: ParagraphAlign.LEFT,
            fontSizePx = metrics.fontSizePx * (style.fontSizeScale ?: 1f),
            spaceBeforePx = spacingPx(style.spaceBefore, StyleField.SPACE_BEFORE),
            spaceAfterPx = spacingPx(style.spaceAfter, StyleField.SPACE_AFTER),
            clamped = clamped.toSet(),
        )
    }
}
