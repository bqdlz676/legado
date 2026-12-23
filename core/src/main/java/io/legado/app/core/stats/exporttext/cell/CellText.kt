package io.legado.app.core.stats.exporttext.cell

/**
 * 单元格转义：CSV 单格口径。
 *
 * 为什么空值给空串而不是 null——下游拼装按字符串流走，null 会迫使每个调用点判空；
 * 本件统一在入口把 null 折成空串，上层只处理 String。
 *
 * 转义规则：含逗号 / 双引号 / 换行（含回车）时整体加双引号包裹，内部引号翻倍；
 * 其余字符原样返回。口径与 [io.legado.app.core.stats.exporttext.csv.CsvQuote] 同源。
 */
object CellText {

    /** 行内需要包裹引号的字符判定。 */
    private fun needsQuote(raw: String): Boolean =
        raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }

    /** 原始值归一：null → 空串；其余原样返回（未转义）。 */
    fun raw(value: String?): String = value ?: ""

    /**
     * 转义为可落盘的单格文本。
     * @param value 原始格；null 折为空串。
     * @return 已转义、可直接拼接的单元格文本。
     */
    fun escape(value: String?): String {
        val s = value ?: return ""
        if (!needsQuote(s)) return s
        val doubled = s.replace("\"", "\"\"")
        return "\"$doubled\""
    }
}
