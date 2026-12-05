package io.legado.app.core.a2.tabled2

/**
 * tabled2 辅助件：三态标记、对齐族、单元格、行、对齐行、表格块与扫描回执。
 *
 * 本包自声明三态，不跨包引用；与既有 tablex2 / sandtable2 / text/layout/table 下的表格
 * 实现并存作对照，互不挂接。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 表格表头 / 对齐行 / 数据行列数一致，单元格与对齐口径全部正常命中。
 * - [ASSUMED] 推定态：数据行列数不足按空单元格补位；对齐列数不足按 NONE 补齐；
 *   单元格裁剪 / 转义口径为兜底推定。
 * - [CLAMPED] 钳制态：数据行列数超出表头列数被截断；对齐列数超出被丢弃；跳变被收回。
 * - [INVALID] 非法态：表头拆不出列、空行表占位；回执不进正式排版口径。
 */
enum class Table2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 列对齐族：左 / 中 / 右 / 未声明。 */
enum class CellAlign2 { LEFT, CENTER, RIGHT, NONE }

/**
 * 一个单元格回执。
 *
 * @param text 去转义、去首尾空白后的单元格文本
 * @param raw  单元格原始片段（未去转义），供回源核对
 * @param escaped 片段内是否出现过转义竖线 `\|`（或转义反斜杠 `\\`）
 * @param empty 裁剪后是否为空单元格
 */
data class TableCell2(
    val text: String,
    val raw: String,
    val escaped: Boolean,
    val empty: Boolean,
)

/**
 * 一行单元格回执。
 *
 * @param index 行序号（相对入参行表，0 起）
 * @param cells 行内单元格列表
 * @param raw   原始整行文本（未裁剪）
 */
data class TableRow2(
    val index: Int,
    val cells: List<TableCell2>,
    val raw: String,
)

/**
 * 对齐行回执：逐列对齐族列表，长度与表头列数对齐。
 *
 * @param aligns 各列对齐族；缺列补 [CellAlign2.NONE]
 */
data class TableAlign2(
    val aligns: List<CellAlign2>,
)

/**
 * 一个完整表格块回执。
 *
 * @param header      表头行
 * @param align       对齐行回执
 * @param rows        数据行（不含表头与对齐行）
 * @param colCount    表头列数（补位 / 截断均以此为准）
 * @param paddedRows  列数不足被空单元格补位的数据行数
 * @param clampedRows 列数超出被截断的数据行数
 * @param emptyCells  全块空单元格计数（含表头）
 * @param mark        整块三态标记
 * @param issues      口径留痕条目（可回源复核）
 */
data class TableBlock2(
    val header: TableRow2,
    val align: TableAlign2,
    val rows: List<TableRow2>,
    val colCount: Int,
    val paddedRows: Int,
    val clampedRows: Int,
    val emptyCells: Int,
    val mark: Table2Mark2,
    val issues: List<String>,
)

/**
 * 整份行表扫描回执：逐块表格 + 非表格行计数。
 *
 * @param blocks        识别出的表格块（顺序与行表一致）
 * @param scannedLines   扫描入账行数
 * @param nonTableLines 未入账任何表格块的行数
 */
data class TableScan2(
    val blocks: List<TableBlock2>,
    val scannedLines: Int,
    val nonTableLines: Int,
)
