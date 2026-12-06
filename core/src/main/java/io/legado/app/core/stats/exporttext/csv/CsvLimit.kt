package io.legado.app.core.stats.exporttext.csv

import io.legado.app.core.stats.exporttext.cell.CellWidth

/**
 * 导出限额：行数上限 + 单行长度上限。
 *
 * 超限截断，并在表尾追加一行说明；截断计数经 [LimitedResult] 留痕。
 * 为什么截断而不是拒导——报表可能很大，宁肯给残缺但可读的一段，也不返回空文件。
 * 行长按可见宽度（[CellWidth]）估算，与对齐口径一致。
 */
object CsvLimit {

    /** 限额结果：截断后的表、原始行数、各类截断计数与是否截断标记。 */
    data class LimitedResult(
        val table: CsvTable,
        val originalRows: Int,
        val keptRows: Int,
        val rowsCut: Int,
        val linesCut: Int,
        val truncated: Boolean,
    )

    /** 表尾说明行文案前缀。 */
    const val NOTICE_PREFIX = "…导出已截断："

    /** 按可见宽度裁字：放不下的整字符丢弃，不全角切半。 */
    private fun cutToWidth(cell: String, maxWidth: Int): String {
        var w = 0
        val sb = StringBuilder()
        for (ch in cell) {
            val cw = if (CellWidth.isFullWidth(ch)) 2 else 1
            if (w + cw > maxWidth) break
            sb.append(ch)
            w += cw
        }
        return sb.toString()
    }

    /**
     * 套用限额。
     * @param table 已归一的表。
     * @param maxRows 数据行上限（不含说明行）；≤0 表示不限行数。
     * @param maxLineChars 单行字符可见宽度上限；≤0 表示不限行长。
     */
    fun apply(table: CsvTable, maxRows: Int, maxLineChars: Int): LimitedResult {
        val original = table.rows.size
        var linesCut = 0

        val widthCut = if (maxLineChars > 0) {
            table.rows.map { row ->
                row.map { cell ->
                    if (CellWidth.measure(cell) > maxLineChars) {
                        linesCut += 1
                        cutToWidth(cell, maxLineChars)
                    } else {
                        cell
                    }
                }
            }
        } else {
            table.rows
        }

        var rowsCut = 0
        val kept = if (maxRows > 0 && widthCut.size > maxRows) {
            rowsCut = widthCut.size - maxRows
            widthCut.take(maxRows)
        } else {
            widthCut
        }

        val notice = when {
            rowsCut > 0 && linesCut > 0 ->
                "$NOTICE_PREFIX 行数限 ${maxRows}、单行限 ${maxLineChars} 字符"
            rowsCut > 0 -> "$NOTICE_PREFIX 仅保留前 ${maxRows} 行"
            linesCut > 0 -> "$NOTICE_PREFIX 单行超出 ${maxLineChars} 字符已截断"
            else -> ""
        }

        val finalRows = if (notice.isNotEmpty()) kept + listOf(listOf(notice)) else kept
        val out = CsvTable.create(table.header, finalRows)

        return LimitedResult(
            table = out,
            originalRows = original,
            keptRows = kept.size,
            rowsCut = rowsCut,
            linesCut = linesCut,
            truncated = rowsCut > 0 || linesCut > 0,
        )
    }
}
