package io.legado.app.core.stats.exporttext.csv

/**
 * 整行引号判定与包裹：口径与 CellText 一致（逗号 / 双引号 / 换行）。
 *
 * 为什么单列一件——整行包裹用于已拼好的整行文本（如表尾说明行），
 * 单格转义走 [io.legado.app.core.stats.exporttext.cell.CellText]；
 * 两处规则同源，避免一处改了口径、另一处漂移。
 */
object CsvQuote {

    /** 整行是否需要引号包裹。 */
    fun needsQuote(line: String): Boolean =
        line.any { it == ',' || it == '"' || it == '\n' || it == '\r' }

    /**
     * 包裹：内部引号翻倍，再整体加双引号；无需包裹时原样返回。
     */
    fun wrap(line: String): String {
        if (!needsQuote(line)) return line
        return "\"" + line.replace("\"", "\"\"") + "\""
    }
}
