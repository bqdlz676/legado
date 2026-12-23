package io.legado.app.core.chronicle.table2

/**
 * 对齐后的一行。
 *
 * @param cells 补齐后的各列文本；超宽单元格保留全文，不截断
 * @param overflow 任一列单元格原始长度超过列宽即 true
 */
data class Row(val cells: List<String>, val overflow: Boolean) {

    companion object {
        /**
         * 按列宽补齐：第 i 列补空格至 [widths][i]；单元格长于列宽标 [Row.overflow]，
         * 原文保留不截断。列宽缺省按 0 处理（不补宽，也不因缺省宽度误判超宽）。
         */
        fun align(cells: List<String>, widths: List<Int>): Row {
            var overflow = false
            val aligned = cells.mapIndexed { i, cell ->
                val w = widths.getOrElse(i) { 0 }
                if (w > 0 && cell.length > w) overflow = true
                if (w <= 0 || cell.length >= w) cell else cell + " ".repeat(w - cell.length)
            }
            return Row(cells = aligned, overflow = overflow)
        }
    }
}
