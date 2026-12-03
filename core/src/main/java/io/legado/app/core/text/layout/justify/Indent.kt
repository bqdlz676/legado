package io.legado.app.core.text.layout.justify

/**
 * 行缩进口径：首行缩进 = 字宽 × 字数；缩进只占版心位置，不进两端对齐拉伸预算。
 *
 * 〔为什么不占拉伸预算〕缩进是排版约定的固定边距；若把缩进宽也算进可拉伸余量，段首行会被
 * 多拉一个字宽出头，段首与段中视觉错位。故拉伸目标宽 = 可用宽 − 本行左缩进，缩进本身不可伸。
 */
object Indent {

    /**
     * 缩进策略：缩进字数 + 首行缩进 / 悬挂缩进二选一。
     *
     * @param firstLineChars 缩进字数（按单字宽折算）；0 表示顶格。
     * @param hanging false = 首行缩进：段首行右移缩进宽、其余行顶格；
     *   true = 悬挂缩进：段首行顶格、其余行整体右移缩进宽。
     */
    data class Policy(
        val firstLineChars: Int,
        val hanging: Boolean,
    ) {

        /** 段首行左缩进宽：悬挂时段首顶格，否则取字数 × 单字宽。 */
        fun firstLineOffset(charWidth: Float): Float =
            if (hanging) 0f else firstLineChars.coerceAtLeast(0) * charWidth

        /** 段内其余行左缩进宽：悬挂时取字数 × 单字宽，否则顶格。 */
        fun hangingOffset(charWidth: Float): Float =
            if (hanging) firstLineChars.coerceAtLeast(0) * charWidth else 0f

        /** 按本行是否段首解析左缩进宽；段首走首行口径，其余行走悬挂口径。 */
        fun resolve(isParagraphStart: Boolean, charWidth: Float): Float =
            if (isParagraphStart) firstLineOffset(charWidth) else hangingOffset(charWidth)
    }
}
