package io.legado.app.help

/**
 * Resolves chapter-relative half-open highlight ranges onto laid-out text columns.
 * 为什么单独成层：章节坐标与排版列是两套口径，本层只做区间到列的重叠映射，标题/正文分道由开关控制，不碰绘制与裁决。
 */
object HighlightMatcher {
    /**
     * 章节相对半开区间 + 样式 + 标题/正文开关。
     * 为什么带 applyToTitle/applyToBody：同一区间可只作用于标题或正文，避免正文高亮漏到标题行。
     */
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

    /**
     * 一行排版规格：列长、段落尾、标题标记、缩位列。
     * 为什么只传元数据：匹配层据此算坐标重叠，不持有字形或画布，便于纯 JVM 单测。
     */
    data class LineSpec(
        val charSize: Int,
        val columnCharLengths: List<Int>,
        val isParagraphEnd: Boolean,
        val isTitle: Boolean = false,
        val paragraphIndentColumns: List<Boolean> = emptyList()
    )

    /**
     * 把高亮区间逐列映射到排版结果；缩位列保留章节偏移但自身不上色。
     * 为什么列级裁决外推：重叠混色归约、生效档与拒绝回退统一交 [HighlightWire]，本层只判坐标重叠，口径不重复实现。
     */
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
