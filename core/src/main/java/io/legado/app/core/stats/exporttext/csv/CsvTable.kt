package io.legado.app.core.stats.exporttext.csv

/**
 * 不可变表：表头 + 行集合。
 *
 * 构造时归一：行短于表头补空列，行长于表头截断；被截掉的格子计入 [droppedCells] 留痕。
 * 为什么在构造时归一而不是留到拼装——列数不一致是脏数据，入口一次算死，下游不再判空判长。
 *
 * @param header 表头行。
 * @param rows 归一后的数据行（每行列数与表头一致）。
 * @param columns 列数（表头宽度）。
 * @param droppedCells 超出表头被截断的格子总数。
 */
data class CsvTable(
    val header: List<String>,
    val rows: List<List<String>>,
    val columns: Int,
    val droppedCells: Int,
) {
    companion object {

        /**
         * 归一入口：补齐 / 截断每行至 [header] 宽度。
         * @param header 表头；列数取其宽度。
         * @param rows 原始数据行；null 格子由拼装层转义为空串。
         */
        fun create(header: List<String>, rows: List<List<String>>): CsvTable {
            val cols = header.size
            var dropped = 0
            val normalized = rows.map { row ->
                when {
                    row.size < cols -> row + List(cols - row.size) { "" }
                    row.size > cols -> {
                        dropped += row.size - cols
                        row.take(cols)
                    }
                    else -> row
                }
            }
            return CsvTable(
                header = header,
                rows = normalized,
                columns = cols,
                droppedCells = dropped,
            )
        }
    }
}
