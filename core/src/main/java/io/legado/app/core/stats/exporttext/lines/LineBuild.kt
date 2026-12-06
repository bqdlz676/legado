package io.legado.app.core.stats.exporttext.lines

import io.legado.app.core.stats.exporttext.cell.CellWidth

/**
 * 键值行对齐排版：标签列宽取最长标签，对齐档左 / 右。
 *
 * 为什么标签列宽按可见宽度——全角标签占两格，按字符数补空格会错位；
 * 分隔符固定两空格，值列紧随其后；每行末尾带 `\n`。
 */
object LineBuild {

    /** 标签对齐档。 */
    enum class Align { LEFT, RIGHT }

    private const val SEP = "  "
    private const val LINE_END = "\n"
    private const val INDENT_STEP = "  "

    /** 补空格至可见宽度 [width]；左对齐补右，右对齐补左。 */
    private fun pad(text: String, width: Int, align: Align): String {
        val gap = width - CellWidth.measure(text)
        if (gap <= 0) return text
        return if (align == Align.LEFT) text + " ".repeat(gap) else " ".repeat(gap) + text
    }

    /**
     * 排成对齐文本。
     * @param rows 键值行批；空批返回空串（兜底走 [LineEmpty]）。
     * @param align 标签对齐档，默认左对齐。
     */
    fun build(rows: List<LineRow>, align: Align = Align.LEFT): String {
        if (rows.isEmpty()) return ""
        val width = CellWidth.widest(rows.map { it.label })
        val sb = StringBuilder()
        rows.forEach { row ->
            sb.append(INDENT_STEP.repeat(row.level))
                .append(pad(row.label, width, align))
                .append(SEP)
                .append(row.value)
                .append(LINE_END)
        }
        return sb.toString()
    }
}
