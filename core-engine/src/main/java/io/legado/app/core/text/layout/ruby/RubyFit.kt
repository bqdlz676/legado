package io.legado.app.core.text.layout.ruby

/**
 * 单块注音的尺寸裁决：自然宽、正文宽、压缩比、左偏移、可读下限标记。
 *
 * 〔字宽口径〕注音逐字进字身格，一字前进量取一个注音字号宽（全字格口径，与正文格位一致）；
 * 拼音字母半角等更细的字形度量归渲染接线层，本件只按格给几何，不持字体度量表。
 */
object RubyFit {

    /** 默认压缩下限：注音压到自然宽此倍数以下即不可读；可按主题注入更严 / 更宽的值。 */
    const val DEFAULT_MIN_RATIO: Float = 0.5f

    /**
     * 算一块注音在其覆盖正文块上的落位宽度与偏移。
     *
     * @param span 注音块；invalid 块自然宽记 0，不参与压缩。
     * @param baseWidthsPx 正文逐字宽（px），按字位序对齐。
     * @param rubyCharSizePx 注音单字前进量（px），来自 [RubySpec.rubySizePx]。
     * @param minRatio 压缩下限：压缩比低于此值标 [RubyFitResult.tight]，不再继续压。
     */
    fun fit(
        span: RubySpan,
        baseWidthsPx: List<Float>,
        rubyCharSizePx: Float,
        minRatio: Float = DEFAULT_MIN_RATIO,
    ): RubyFitResult {
        val bodyWidth = bodyWidth(span, baseWidthsPx)
        val natural = span.rubyText.length * rubyCharSizePx

        if (span.invalid || natural <= 0f) {
            return RubyFitResult(
                bodyWidthPx = bodyWidth,
                rubyNaturalWidthPx = 0f,
                placedWidthPx = 0f,
                leftOffsetPx = 0f,
                compressRatio = 1f,
                compressed = false,
                tight = false,
            )
        }

        // 窄于正文：注音居中压在正文块上方，两侧留白均分。
        if (natural <= bodyWidth) {
            val left = (bodyWidth - natural) / 2f
            return RubyFitResult(
                bodyWidthPx = bodyWidth,
                rubyNaturalWidthPx = natural,
                placedWidthPx = natural,
                leftOffsetPx = left,
                compressRatio = 1f,
                compressed = false,
                tight = false,
            )
        }

        // 宽于正文：按比例压到正文宽；低于可读下限则停在下限并标 tight。
        val rawRatio = bodyWidth / natural
        if (rawRatio < minRatio) {
            val kept = natural * minRatio
            return RubyFitResult(
                bodyWidthPx = bodyWidth,
                rubyNaturalWidthPx = natural,
                placedWidthPx = kept,
                leftOffsetPx = 0f,
                compressRatio = minRatio,
                compressed = true,
                tight = true,
            )
        }
        return RubyFitResult(
            bodyWidthPx = bodyWidth,
            rubyNaturalWidthPx = natural,
            placedWidthPx = bodyWidth,
            leftOffsetPx = 0f,
            compressRatio = rawRatio,
            compressed = true,
            tight = false,
        )
    }

    /** 覆盖区间正文宽；越界字位记 0，不抛越界异常（上层数据缺损由统计留痕）。 */
    private fun bodyWidth(span: RubySpan, baseWidthsPx: List<Float>): Float {
        var sum = 0f
        for (i in span.baseStart until span.baseEnd) {
            if (i in baseWidthsPx.indices) sum += baseWidthsPx[i]
        }
        return sum
    }
}

/**
 * 单块拟合结果。
 *
 * @property bodyWidthPx 覆盖正文块宽（px）。
 * @property rubyNaturalWidthPx 注音未压缩自然宽（px）。
 * @property placedWidthPx 落位宽（px）：未压缩取自然宽，压缩后取压后宽。
 * @property leftOffsetPx 注音块相对正文块左沿的左偏移；窄于正文居中，宽于正文压齐左沿。
 * @property compressRatio 落位宽 / 自然宽；未压缩为 1；tight 时为压缩下限。
 * @property compressed 是否宽于正文发生过压缩。
 * @property tight 压缩已低于可读下限仍超宽：保留下限宽，交上层换字号阶或转旁注。
 */
data class RubyFitResult(
    val bodyWidthPx: Float,
    val rubyNaturalWidthPx: Float,
    val placedWidthPx: Float,
    val leftOffsetPx: Float,
    val compressRatio: Float,
    val compressed: Boolean,
    val tight: Boolean,
)
