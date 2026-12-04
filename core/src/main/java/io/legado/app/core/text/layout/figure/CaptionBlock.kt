package io.legado.app.core.text.layout.figure

/** 图注对齐：居中（整版插图惯例）或右对齐（器物图落款式）。 */
enum class CaptionAlign { CENTER, RIGHT }

/**
 * 图注折行后的一行。
 *
 * @property text 行内文本；续行不含前缀，前缀宽度由 [indent] 让出。
 * @property indent 续行左缩进（= 前缀加全角空格的宽），使续行与注文首字对齐。
 */
data class CaptionLine(val text: String, val indent: Float)

/**
 * 图注排布块：小字号（[fontRatio] 注入）、对齐方式、折行后的行与注文总高。
 *
 * 〔折行口径〕前缀（图一）与注文之间加一个全角空格；注文超版心宽折行，
 * 续行缩进到注文首字。为什么续行必须对齐首字：前缀占走的宽度不让出来，
 * 第二行注文会顶到前缀正下方，版心左右不齐，古刻本版式上属硬伤。
 *
 * @property fontRatio 注文字号相对正文字号的倍数（注入，不内置死值）。
 */
data class CaptionBlock(
    val align: CaptionAlign,
    val fontRatio: Float,
    val lines: List<CaptionLine>,
    val lineHeight: Float,
) {

    /** 注文总高：行数 × 行高；无行（空注文不成立时）给 0。 */
    val height: Float get() = lines.size * lineHeight

    companion object {

        /** 前缀与注文之间的全角空格：与汉字字宽对齐，不用半角空隙。 */
        private const val FULL_SPACE = "　"

        /** 注文行高倍数：小字注文行距略紧于正文，1.4 倍为刻印惯例值。 */
        private const val LINE_HEIGHT_RATIO = 1.4f

        /**
         * 组装图注。
         *
         * @param prefix 图序前缀，如「图一」；可为空串（无字序号时只排注文）。
         * @param note 注文原文；空注文只出前缀行。
         * @param align 对齐方式。
         * @param metrics 版心度量（取正文字号、注文倍数、版心宽）。
         * @param measure 文本宽度度量；默认按每字 1em（全角汉字口径），
         *        接入真实字体后可替换为字体度量，折行裁决口径不变。
         */
        fun compose(
            prefix: String,
            note: String,
            align: CaptionAlign,
            metrics: FigureMetrics,
            measure: (String, Float) -> Float = ::defaultWidth,
        ): CaptionBlock {
            val fontSize = metrics.bodyFontSize * metrics.captionRatio
            val prefixSlot = measure(prefix + FULL_SPACE, fontSize)
            val firstBudget = metrics.contentWidth - prefixSlot
            val restBudget = metrics.contentWidth - prefixSlot
            val lineHeight = fontSize * LINE_HEIGHT_RATIO

            val chars = note.toCharArray()
            var i = 0

            val first = StringBuilder()
            while (i < chars.size && measure(first.toString() + chars[i], fontSize) <= firstBudget) {
                first.append(chars[i])
                i += 1
            }
            val lines = mutableListOf(CaptionLine(prefix + FULL_SPACE + first.toString(), 0f))

            while (i < chars.size) {
                val rest = StringBuilder()
                while (i < chars.size && measure(rest.toString() + chars[i], fontSize) <= restBudget) {
                    rest.append(chars[i])
                    i += 1
                }
                if (rest.isEmpty()) {
                    // 单字即超宽的坏字形：兜底独占一行，不丢字符、不抛异常。
                    rest.append(chars[i])
                    i += 1
                }
                lines += CaptionLine(rest.toString(), prefixSlot)
            }

            return CaptionBlock(
                align = align,
                fontRatio = metrics.captionRatio,
                lines = lines,
                lineHeight = lineHeight,
            )
        }

        /** 默认度量：全角口径下每字占一个字号宽；代理对按 UTF-16 码元计长。 */
        private fun defaultWidth(text: String, fontSize: Float): Float = text.length * fontSize
    }
}
