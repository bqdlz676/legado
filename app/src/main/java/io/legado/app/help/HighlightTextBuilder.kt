package io.legado.app.help

object HighlightTextBuilder {

    /** 一行文本 + 段落尾标记；段落尾换行占一个章节坐标，供匹配层对齐区间偏移。 */
    data class LineInput(
        val text: String,
        val isParagraphEnd: Boolean
    )

    /**
     * 拼出章节坐标用排版文本；段落尾补换行。
     * 为什么排版文本是坐标唯一来源：高亮区间按这份文本的下标定位，换行占位口径一致才能命中正确列。
     */
    fun build(lines: List<LineInput>): String = buildString {
        lines.forEach { line ->
            append(line.text)
            if (line.isParagraphEnd) append('\n')
        }
    }
}
