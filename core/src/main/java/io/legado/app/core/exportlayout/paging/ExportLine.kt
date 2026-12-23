package io.legado.app.core.exportlayout.paging

/**
 * 导出版式·分页行模型。
 *
 * @property text 行文本。
 * @property paraId 所属段序号；孤行回收按段归属判断首尾行。
 * @property isParaStart 本行是否为段首行；段首行落在页底不算孤行。
 */
data class ExportLine(
    val text: String,
    val paraId: Int,
    val isParaStart: Boolean,
)

/**
 * 导出版式·一页落版：行序列 + 页序号；不可变。
 *
 * @property index 页序号（0 起）。
 * @property lines 本页行序列，阅读顺序不变。
 */
data class ExportPage(
    val index: Int,
    val lines: List<ExportLine>,
)
