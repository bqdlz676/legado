package io.legado.app.core.text.layout.table

/**
 * 单元格横向对齐方向；换行折行后对齐口径由渲染层执行，本件只记标记。
 *
 * 为什么单列枚举：两端对齐（justify）在窄列折行时末行不可拉伸，与换行存在天然冲突，
 * 冲突口径见交付报告「二阶三阶影响」，此处不替渲染层裁决。
 */
enum class CellAlign {
    LEFT,
    CENTER,
    RIGHT,
}

/**
 * 列定义：名、相对权重、列宽下限、对齐。
 *
 * @property name 列名；表头重复时按此名回写列头，overflowCols 也按名上报。
 * @property weight 剩余宽度的相对分配权重；≤0 视为 0，不参与权重摊分。
 * @property minWidth 列宽下限（px）：先落下限，再按权重分剩余，下限不可被权重压穿。
 * @property align 单元格对齐方向。
 */
data class TableColumn(
    val name: String,
    val weight: Double,
    val minWidth: Int,
    val align: CellAlign,
)

/**
 * 一行单元格；格序与列序一一对应，格数不足时缺格按空串由排版层兜底，不抛。
 *
 * @property cells 各格文本，按列序入序；本件不做内部分行，折行列宽在列宽件算。
 */
data class TableRow(val cells: List<String>) {

    /** 本行格数。 */
    val cellCount: Int get() = cells.size

    companion object {
        /** rows(cells)：按入序造一行；调用方保证格数与列数一致，缺格由排版层补空。 */
        fun rows(vararg cells: String): TableRow = TableRow(cells.toList())
    }
}

/**
 * 表格模型：列定义 + 正文行 + 表头行 + 合计行；纯数据，不绑定排版结果。
 *
 * @property columns 列定义，序与格序对应。
 * @property bodyRows 正文数据行。
 * @property headerRows 表头行：跨页时按口径在每页顶部重复。
 * @property footerRows 合计行：不单独成页，与末行同页。
 */
data class TableModel(
    val columns: List<TableColumn>,
    val bodyRows: List<TableRow>,
    val headerRows: List<TableRow> = emptyList(),
    val footerRows: List<TableRow> = emptyList(),
) {

    /** 列数；空表为 0。 */
    val columnCount: Int get() = columns.size

    /** 正文行数；不含表头与合计行。 */
    val bodyRowCount: Int get() = bodyRows.size

    companion object {
        /** columns(...)：按入序登记列；权重分配与下限保护在列宽件执行。 */
        fun columns(vararg column: TableColumn): List<TableColumn> = column.toList()
    }
}
