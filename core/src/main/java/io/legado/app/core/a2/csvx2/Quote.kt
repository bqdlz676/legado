package io.legado.app.core.a2.csvx2

/**
 * 字段转义结果。
 *
 * @param escaped 转义后的字段串；invalid 时为空串
 * @param quoted 是否被引号包裹（含逗号 / 引号 / 换行才需要包裹）
 * @param invalid 输入为 null：无法判定字段内容，拒收并留痕
 */
data class EscapedField(
    val escaped: String,
    val quoted: Boolean,
    val invalid: Boolean,
)

/**
 * CSV 字段转义：把普通字段串转成可落行的 CSV 字段。
 *
 * 为什么只在必要时加引号：无特殊字符的字段裸写最省列宽；一旦含逗号（会被切成
 * 多列）、引号（会被误认包裹符）或换行（会被当成新行），必须整段包裹，内部引号
 * 翻倍成对出现，与切分器的转义口径互为逆操作。
 */
object CsvQuote {

    /** 触发包裹的字符：逗号切列、引号包裹、换行断行。 */
    private fun needsQuote(raw: String): Boolean =
        raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }

    /**
     * 转义单个字段。
     *
     * @param raw 原始字段；null 判 invalid，不臆造空字段
     */
    fun escape(raw: String?): EscapedField {
        if (raw == null) {
            return EscapedField(escaped = "", quoted = false, invalid = true)
        }
        if (!needsQuote(raw)) {
            return EscapedField(escaped = raw, quoted = false, invalid = false)
        }
        val doubled = raw.replace("\"", "\"\"")
        return EscapedField(
            escaped = "\"$doubled\"",
            quoted = true,
            invalid = false,
        )
    }
}
