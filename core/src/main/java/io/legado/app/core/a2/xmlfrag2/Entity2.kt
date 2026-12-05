package io.legado.app.core.a2.xmlfrag2

/**
 * 实体展开辅助件（纯函数，不持状态）。
 *
 * 覆盖 XML 五类命名实体与十进制 / 十六进制字符引用；未知实体名、未闭合实体、
 * 越界码点按原文字面保留并记 [XmlFrag2Mark2.ASSUMED]，不抛异常出内核边界。
 * 本件只做字面量还原，标签与属性扫描归 [XmlFragParser2]。
 */
object Entity2 {

    /** 五类命名实体映射。 */
    private val named: Map<String, String> = mapOf(
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
    )

    /**
     * 展开一段文本内的全部实体引用。
     *
     * @return 展开后文本与兜底标记；任一实体未能还原时整体记 ASSUMED。
     */
    fun expand(text: String): Pair<String, XmlFrag2Mark2> {
        val out = StringBuilder(text.length)
        var assumed = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '&') {
                val semi = text.indexOf(';', i + 1)
                val delim = nextDelimiter(text, i + 1)
                if (semi != -1 && (delim == -1 || semi < delim)) {
                    val token = text.substring(i + 1, semi)
                    val decoded = decode(token)
                    if (decoded != null) {
                        out.append(decoded)
                        i = semi + 1
                        continue
                    }
                    assumed = true
                    out.append('&')
                    i++
                } else {
                    // 未闭合实体：按字面保留 &，继续向后逐字符扫描。
                    assumed = true
                    out.append('&')
                    i++
                }
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString() to if (assumed) XmlFrag2Mark2.ASSUMED else XmlFrag2Mark2.PLAIN
    }

    /** 实体 token 解码；不可还原返 null。 */
    internal fun decode(token: String): String? {
        named[token]?.let { return it }
        if (token.startsWith("#x") || token.startsWith("#X")) {
            val hex = token.substring(2)
            if (hex.isNotEmpty() && hex.all { it.digitToIntOrNull(16) != null }) {
                val code = hex.toInt(16)
                if (code in 0..0x10FFFF) return String(Character.toChars(code))
            }
            return null
        }
        if (token.startsWith("#")) {
            val dec = token.substring(1)
            if (dec.isNotEmpty() && dec.all { it.isDigit() }) {
                val code = dec.toInt()
                if (code in 0..0x10FFFF) return String(Character.toChars(code))
            }
            return null
        }
        return null
    }

    /** 找实体 token 的终止分隔符（空白或 `<`），无分隔返 -1。 */
    private fun nextDelimiter(s: String, from: Int): Int {
        for (k in from until s.length) {
            if (s[k].isWhitespace() || s[k] == '<') return k
        }
        return -1
    }
}
