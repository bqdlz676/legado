package io.legado.app.core.text.layout.excerptstyle

/** 字号倍率兜底档：倍率越界时引文回落到正文的九成；引文不许比正文更大。 */
const val EXCERPT_FALLBACK_SIZE_SCALE = 0.9

/**
 * 引文段级规格：缩进、字号倍率、嵌套层数、是否保留引号，以及归一留痕标记。
 * 纯数据快照，不绑渲染；折行、落位、分页归后续排版件。
 *
 * @property indentPx 归一后的基础缩进（px）；原始值为负时钳到 0。
 * @property sizeScale 归一后的字号倍率；越界时回落到 [EXCERPT_FALLBACK_SIZE_SCALE]。
 * @property nestedLevel 归一后的嵌套层数；负值归 0。
 * @property keepQuoteMarks 是否保留原文引号；false 仅表示排版上去掉，不删数据。
 * @property invalid 原始规格任一维越界、被本件兜底归一的标记。
 * @property clamped 缩进为负被钳到 0 的留痕；区分「本来就是 0」与「负缩进被压平」。
 * @property assumed 字号倍率越界、采用兜底档的留痕；区分「规格给定」与「本件假设」。
 * @property marksDropped 排版决定去掉引号、但原文本带引号的留痕；引号被去掉是排版选择，不是数据丢失。
 */
data class QuoteSpec(
    val indentPx: Int,
    val sizeScale: Double,
    val nestedLevel: Int,
    val keepQuoteMarks: Boolean,
    val invalid: Boolean,
    val clamped: Boolean,
    val assumed: Boolean,
    val marksDropped: Boolean,
) {

    companion object {

        /** 中文弯角引号与直角引号、单双引号集合；书名号《》归出处拆分，不算引号。 */
        private val QUOTE_MARKS = setOf('「', '」', '『', '』', '“', '”', '‘', '’', '"', '\'')

        /** 原文是否带引号；供 marksDropped 判定，也供上层装饰件复用同一口径。 */
        fun hasQuoteMarks(text: String): Boolean = text.any { it in QUOTE_MARKS }

        /**
         * 归一入口：原始值越界时按各维兜底，并留下对应标记；重复调用同一输入结果一致。
         *
         * @param rawIndentPx 原始基础缩进（px）；<0 钳 0 并标 [QuoteSpec.clamped]。
         * @param rawSizeScale 原始字号倍率；≤0 或 >1 回落 0.9 并标 [QuoteSpec.assumed]。
         * @param rawNestedLevel 原始嵌套层数；<0 归 0。
         * @param keepQuoteMarks 是否保留引号；false 且原文带引号时标 [QuoteSpec.marksDropped]。
         * @param rawText 原文片段；仅用于识别是否带引号，不参与缩进与倍率计算。
         */
        fun create(
            rawIndentPx: Int,
            rawSizeScale: Double,
            rawNestedLevel: Int,
            keepQuoteMarks: Boolean,
            rawText: String = "",
        ): QuoteSpec {
            val invalidIndent = rawIndentPx < 0
            val indent = if (invalidIndent) 0 else rawIndentPx

            val invalidScale = rawSizeScale <= 0.0 || rawSizeScale > 1.0
            val scale = if (invalidScale) EXCERPT_FALLBACK_SIZE_SCALE else rawSizeScale

            val invalidLevel = rawNestedLevel < 0
            val level = if (invalidLevel) 0 else rawNestedLevel

            val invalid = invalidIndent || invalidScale || invalidLevel
            val marksDropped = !keepQuoteMarks && hasQuoteMarks(rawText)

            return QuoteSpec(
                indentPx = indent,
                sizeScale = scale,
                nestedLevel = level,
                keepQuoteMarks = keepQuoteMarks,
                invalid = invalid,
                clamped = invalidIndent,
                assumed = invalidScale,
                marksDropped = marksDropped,
            )
        }
    }
}
