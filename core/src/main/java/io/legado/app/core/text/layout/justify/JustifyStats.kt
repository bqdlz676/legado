package io.legado.app.core.text.layout.justify

/**
 * 对齐行统计：拉伸行数、overflow 行数、平均拉伸量。
 *
 * 〔口径〕平均拉伸量只取被拉伸的行：总拉伸量 / 拉伸行数；无拉伸行记 0，不拿总行数稀释。
 * 统计只读结果快照，不回写对齐裁决。
 */
data class JustifyStats(
    val lineCount: Int,
    val stretchedLineCount: Int,
    val overflowLineCount: Int,
    val averageStretch: Float,
) {

    /** 拉伸占比：拉伸行 / 总行数；纯看板派生量，不参与对齐裁决。 */
    val stretchRatio: Float
        get() = if (lineCount == 0) 0f else stretchedLineCount.toFloat() / lineCount

    companion object {

        /** 汇总一组行结果；空列表给全零统计，不抛空指针。 */
        fun summarize(results: List<JustifyResult>): JustifyStats {
            val total = results.size
            var stretched = 0
            var overflow = 0
            var totalStretch = 0f
            for (result in results) {
                if (result.stretched) {
                    stretched += 1
                    totalStretch += result.stretchAmount
                }
                if (result.overflow) overflow += 1
            }
            val average = if (stretched == 0) 0f else totalStretch / stretched
            return JustifyStats(
                lineCount = total,
                stretchedLineCount = stretched,
                overflowLineCount = overflow,
                averageStretch = average,
            )
        }
    }
}

