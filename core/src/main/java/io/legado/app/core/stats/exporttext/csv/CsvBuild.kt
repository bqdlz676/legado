package io.legado.app.core.stats.exporttext.csv

import io.legado.app.core.stats.exporttext.cell.CellText

/**
 * CSV 拼装：表头 + 行集合拼成一次导出的整段文本。
 *
 * 口径：行尾统一 `\n`，末行也带换行；BOM 开关两档（带 / 不带）。
 * 为什么末行也带换行——部分解析器按行读取，末行无换行可能被吞；
 * BOM 仅在 [withBom] 为真时前置 U+FEFF，供电子表格识别 UTF-8。
 * 本件只做纯字符串拼装，不写文件；IO 归接线层。
 */
object CsvBuild {

    private const val SEP = ","
    private const val LINE_END = "\n"
    private const val BOM = "\uFEFF"

    /** 一行：各格经 CellText 转义后以逗号拼接。 */
    private fun line(cells: List<String>): String =
        cells.joinToString(SEP) { CellText.escape(it) }

    /**
     * 拼整段文本。
     * @param table 已归一的不可变表。
     * @param withBom 是否前置 UTF-8 BOM。
     */
    fun build(table: CsvTable, withBom: Boolean): String {
        val sb = StringBuilder()
        if (withBom) sb.append(BOM)
        sb.append(line(table.header)).append(LINE_END)
        table.rows.forEach { sb.append(line(it)).append(LINE_END) }
        return sb.toString()
    }

    /** 便捷入口：由原始表头与行拼，行经 [CsvTable.create] 归一。 */
    fun buildRaw(header: List<String>, rows: List<List<String>>, withBom: Boolean): String =
        build(CsvTable.create(header, rows), withBom)
}
