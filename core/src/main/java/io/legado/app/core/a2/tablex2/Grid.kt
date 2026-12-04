package io.legado.app.core.a2.tablex2

/**
 * 规整后的表格矩阵。
 *
 * @param rows 补齐空串后的矩阵，行内字段数与列宽对齐
 * @param ragged 原始各行长度不一致（已补齐，但留痕供上层知会数据源不齐）
 * @param emptyRow 存在被剔除的全空行
 * @param invalid 行列数为负等非法入参；矩阵不可用
 */
data class GridTable(
    val rows: List<List<String>>,
    val ragged: Boolean,
    val emptyRow: Boolean,
    val invalid: Boolean,
)

/**
 * 表格矩阵规整器：不齐行补空、全空行剔除。
 *
 * 为什么补齐而不是拒收：采集到的脏表常常行列错位，短行补空串能保住表头与
 * 后续列的对位关系；ragged 只留痕不阻断，是否需要回源修数据由上层判断。
 */
object Grid {

    /**
     * 由原始行列表规整。
     *
     * @param rows 原始矩阵；null 按空矩阵处理，不判 invalid（负数口径只在显式维度工厂）
     */
    fun fromRows(rows: List<List<String>>?): GridTable {
        if (rows == null) return GridTable(emptyList(), ragged = false, emptyRow = false, invalid = false)

        val kept = rows.filterNot { row -> row.all { cell -> cell.isBlank() } }
        val emptyRow = kept.size != rows.size
        val ragged = kept.map { it.size }.distinct().size > 1
        val width = kept.maxOfOrNull { it.size } ?: 0
        val padded = kept.map { row -> row + List(width - row.size) { "" } }
        return GridTable(padded, ragged = ragged, emptyRow = emptyRow, invalid = false)
    }

    /**
     * 由显式行列数与扁平单元格构造矩阵。
     *
     * @param rowCount 行数；负数判 invalid
     * @param colCount 列数；负数判 invalid
     * @param cells 扁平单元格，按行优先铺入；不足补空串
     */
    fun create(rowCount: Int, colCount: Int, cells: List<String>): GridTable {
        if (rowCount < 0 || colCount < 0) {
            return GridTable(emptyList(), ragged = false, emptyRow = false, invalid = true)
        }
        val rows = (0 until rowCount).map { r ->
            (0 until colCount).map { c -> cells.getOrNull(r * colCount + c) ?: "" }
        }
        return GridTable(rows, ragged = false, emptyRow = false, invalid = false)
    }
}
