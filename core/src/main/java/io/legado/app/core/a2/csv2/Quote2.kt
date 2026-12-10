package io.legado.app.core.a2.csv2

/**
 * 引号转义辅助件（纯函数，不持状态）。
 *
 * 口径对齐 RFC 4180：字段可用成对双引号包裹；字段内双引号用两个连续双引号转义；
 * 包裹引号本身不进字段文本。本件只做字面量还原，状态扫描归 [CsvParser2]。
 */
object Quote2 {

    /** 字段是否被成对引号包裹：长度 ≥ 2 且首尾均为 `"`。 */
    fun looksQuoted(token: String): Boolean {
        return token.length >= 2 && token.first() == '"' && token.last() == '"'
    }

    /** 解码引号内部文本：连续两个 `"` 还原为单个 `"`。 */
    fun decodeQuotedInner(inner: String): String {
        val out = StringBuilder(inner.length)
        var i = 0
        while (i < inner.length) {
            if (inner[i] == '"' && i + 1 < inner.length && inner[i + 1] == '"') {
                out.append('"')
                i += 2
            } else {
                out.append(inner[i])
                i++
            }
        }
        return out.toString()
    }

    /**
     * 还原单个原始字段：去包裹引号、解码转义；回执带是否被引号包裹标记。
     *
     * @return 解码后文本与 quoted 标记
     */
    fun decodeToken(raw: String): Pair<String, Boolean> {
        return if (looksQuoted(raw)) {
            decodeQuotedInner(raw.substring(1, raw.length - 1)) to true
        } else {
            raw to false
        }
    }
}
