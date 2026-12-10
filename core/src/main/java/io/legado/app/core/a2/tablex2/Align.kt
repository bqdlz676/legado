package io.legado.app.core.a2.tablex2

/** 列对齐方式：左贴边 / 右贴边 / 居中。 */
enum class AlignMode { LEFT, RIGHT, CENTER }

/**
 * 对齐后的表格。
 *
 * @param rows 补齐到列宽后的单元格串
 * @param colWidths 每列最终宽度（截断后口径）
 * @param truncated 存在单元格超列宽上限被截断
 */
data class AlignedTable(
    val rows: List<List<String>>,
    val colWidths: List<Int>,
    val truncated: Boolean,
)

/**
 * 列对齐器：按列内最大显示宽补齐，超上限截断。
 *
 * 为什么宽度按字符码元数兜底：纯 JVM 内核拿不到字体排版度量，CJK 全角字宽、
 * 表情码元都无法在此层精确测量；这里只做定宽对齐的骨架，上层接显示宽度表后
 * 可替换 [displayWidth] 一处口径，对齐与补齐逻辑不动。
 */
object Align {

    /**
     * 对齐一张规整表格。
     *
     * @param grid 待对齐矩阵；invalid 矩阵返空表
     * @param modes 每列对齐方式；缺省列回退 LEFT
     * @param maxWidth 单列宽度上限；非正表示不设上限，超限单元格截断并留痕
     */
    fun align(grid: GridTable, modes: List<AlignMode> = emptyList(), maxWidth: Int = Int.MAX_VALUE): AlignedTable {
        if (grid.invalid || grid.rows.isEmpty()) {
            return AlignedTable(emptyList(), emptyList(), truncated = false)
        }
        val colCount = grid.rows.first().size
        val rawWidths = (0 until colCount).map { col ->
            grid.rows.maxOfOrNull { row -> displayWidth(row[col]) } ?: 0
        }

        var truncated = false
        val fixedWidth = maxWidth > 0 && maxWidth < Int.MAX_VALUE
        val colWidths = rawWidths.map { w -> if (fixedWidth) maxWidth else w }

        val rows = grid.rows.map { row ->
            row.mapIndexed { col, cell ->
                val mode = modes.getOrNull(col) ?: AlignMode.LEFT
                val width = colWidths[col]
                var out = cell
                if (displayWidth(cell) > width) {
                    truncated = true
                    out = cell.substring(0, width)
                }
                pad(out, width, mode)
            }
        }
        return AlignedTable(rows, colWidths, truncated = truncated)
    }

    /** 显示宽度口径：码元长度；接字体宽度表时只改这一处。 */
    private fun displayWidth(text: String): Int = text.length

    /** 按对齐方式补齐到目标宽；居中余数归右侧，保证左右总宽相等。 */
    private fun pad(cell: String, width: Int, mode: AlignMode): String {
        val remainder = width - displayWidth(cell)
        if (remainder <= 0) return cell
        val spaces = " ".repeat(remainder)
        return when (mode) {
            AlignMode.LEFT -> cell + spaces
            AlignMode.RIGHT -> spaces + cell
            AlignMode.CENTER -> {
                val left = remainder / 2
                val right = remainder - left
                " ".repeat(left) + cell + " ".repeat(right)
            }
        }
    }
}
