package io.legado.app.help

/** Resolves chapter-relative half-open highlight ranges onto laid-out text columns. */
object HighlightMatcher {
    data class Range(
        val start: Int,
        val end: Int,
        val style: HighlightStyle,
        val applyToTitle: Boolean = false,
        val applyToBody: Boolean = true,
        /** 冻结五档 token；null 时由 [HighlightWire] 落最低档。 */
        val tierKey: String? = null,
        /** 本层不透明度 [0,1]；null 时由样式颜色 alpha 推导。 */
        val opacity: Double? = null,
    )

    data class LineSpec(
        val charSize: Int,
        val columnCharLengths: List<Int>,
        val isParagraphEnd: Boolean,
        val isTitle: Boolean = false,
        val paragraphIndentColumns: List<Boolean> = emptyList()
    )

    fun resolve(
        pageBase: Int,
        lines: List<LineSpec>,
        ranges: List<Range>
    ): List<List<HighlightStyle?>> {
        val result = ArrayList<List<HighlightStyle?>>(lines.size)
        var lineBase = pageBase
        for (line in lines) {
            var columnPosition = lineBase
            val columnStyles = ArrayList<HighlightStyle?>(line.columnCharLengths.size)
            for ((index, length) in line.columnCharLengths.withIndex()) {
                val columnStart = columnPosition
                val columnEnd = columnPosition + length
                val hits = ArrayList<HighlightWire.HitStyle>()
                for (range in ranges) {
                    // Indentation keeps its chapter offsets, but has no highlight of its own.
                    if (line.paragraphIndentColumns.getOrNull(index) == true) continue
                    if (line.isTitle && !range.applyToTitle ||
                        !line.isTitle && !range.applyToBody
                    ) continue
                    if (length > 0 && columnStart < range.end && columnEnd > range.start) {
                        hits.add(HighlightWire.HitStyle(range.style, range.tierKey, range.opacity))
                    }
                }
                // 列级重叠裁决（混色归约 / 生效档 / 拒绝回退）统一交 [HighlightWire]。
                columnStyles.add(HighlightWire.resolveColumn(hits))
                columnPosition += length
            }
            result.add(columnStyles)
            lineBase += line.charSize + if (line.isParagraphEnd) 1 else 0
        }
        return result
    }
}
