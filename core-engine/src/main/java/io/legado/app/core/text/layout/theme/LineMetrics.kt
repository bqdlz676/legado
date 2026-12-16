package io.legado.app.core.text.layout.theme

/**
 * 单行排版几何度量：ascent / descent / 行高 / 首行基线，全部整数像素；附取整损失回源核对。
 *
 * 〔为什么行高必须取整〕亚像素行高在每帧滚动时被重新光栅化，笔画边缘会出现抖动
 * （亚像素抖动）；整数像素行盒贴合栅格，翻页与滚动时边缘稳定。取整损失 = 原始行高
 * 与整像素行高之差的绝对值，供上层核对取整代价，不参与排版裁决。
 */
data class LineMetrics(
    val ascentPx: Int,
    val descentPx: Int,
    val lineHeightPx: Int,
    val baselinePx: Int,
    val roundingLoss: Float,
    val rawLineHeight: Float,
) {

    companion object {
        /** 上伸比例：字号的 0.8，常规汉字字面量落在 ascent 区间内。 */
        private const val ASCENT_RATIO: Float = 0.8f

        /** 下伸比例：字号的 0.2；ascent + descent 覆盖字面量上下沿。 */
        private const val DESCENT_RATIO: Float = 0.2f

        /** 由字号与行高倍率度量一行；倍率默认 1.6，与字号阶表同口径。 */
        fun measure(fontSize: Float, lineRatio: Float = 1.6f): LineMetrics {
            val rawAscent = fontSize * ASCENT_RATIO
            val rawDescent = fontSize * DESCENT_RATIO
            val rawLineHeight = fontSize * lineRatio
            val ascent = Math.round(rawAscent).toInt()
            val descent = Math.round(rawDescent).toInt()
            val lineHeight = Math.round(rawLineHeight).toInt()
            return LineMetrics(
                ascentPx = ascent,
                descentPx = descent,
                lineHeightPx = lineHeight,
                baselinePx = ascent,
                roundingLoss = Math.abs(rawLineHeight - lineHeight),
                rawLineHeight = rawLineHeight,
            )
        }
    }
}
