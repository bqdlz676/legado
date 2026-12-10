package io.legado.app.core.a2.escape2


/**
 * 转义与反转义内核：HTML 实体表、百分号编码、反斜杠转义、非法序列标注。
 *
 * 为什么解码器分三条支路：HTML 实体、百分号字节组、反斜杠转义的词法边界互不相同；
 * 混在一个状态机里难以给未识别序列留痕。解码顺序固定：反斜杠 → 百分号 → HTML 实体。
 * 纯 JVM 实现，不读网络、不查外部表。
 */
object Escaper2 {

    /** 常用 HTML 命名字体表（名称不含首尾 & 与 ;）。 */
    private val namedEntities: Map<String, String> = mapOf(
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "nbsp" to "\u00A0",
        "copy" to "©",
        "reg" to "®",
        "trade" to "™",
        "hellip" to "…",
        "mdash" to "—",
        "ndash" to "–",
        "laquo" to "«",
        "raquo" to "»",
        "times" to "×",
        "divide" to "÷",
        "euro" to "€",
        "cent" to "¢",
        "pound" to "£",
        "yen" to "¥",
        "sect" to "§",
        "para" to "¶",
        "micro" to "µ",
        "middot" to "·",
        "deg" to "°",
        "brvbar" to "¦",
        "acute" to "´",
        "macr" to "¯",
        "shy" to "",
        "not" to "¬",
        "iquest" to "¿",
        "iexcl" to "¡",
        "sup2" to "²",
        "sup3" to "³",
        "sup1" to "¹",
        "frac12" to "½",
        "frac14" to "¼",
        "frac34" to "¾",
    )

    /** 整份反转义：反斜杠 → 百分号 → HTML 实体，非法序列原文留痕。 */
    fun decodeAll(source: String): EscapeReport2 {
        if (source.isEmpty()) {
            return EscapeReport2("", "", emptyList(), emptyList(), EscapeMark2.INVALID)
        }
        val invalid = mutableListOf<String>()
        val tokens = mutableListOf<EscapeToken2>()
        val afterBackslash = decodeBackslash(source, invalid, tokens)
        val afterPercent = decodePercent(afterBackslash, invalid, tokens)
        val decoded = decodeHtml(afterPercent, invalid, tokens)
        val mark = when {
            tokens.any { it.mark == EscapeMark2.CLAMPED } -> EscapeMark2.CLAMPED
            invalid.isNotEmpty() -> EscapeMark2.ASSUMED
            else -> EscapeMark2.PLAIN
        }
        return EscapeReport2(source, decoded, tokens.toList(), invalid.toList(), mark)
    }

    /** HTML 最小转义：五个结构字符转实体，其余原样。 */
    fun encodeHtml(text: String): String = buildString {
        for (cp in codepoints(text)) {
            when (cp) {
                '&'.code -> append("&amp;")
                '<'.code -> append("&lt;")
                '>'.code -> append("&gt;")
                '"'.code -> append("&quot;")
                '\''.code -> append("&apos;")
                else -> append(String(Character.toChars(cp)))
            }
        }
    }

    /** 百分号编码：字母数字与 `-_.~` 原样，其余按 UTF-8 字节大写十六进制编码。 */
    fun encodePercent(text: String): String {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return buildString {
            for (b in bytes) {
                val v = b.toInt() and 0xFF
                when {
                    v in 0x30..0x39 || v in 0x41..0x5A || v in 0x61..0x7A ||
                        v == 0x2D || v == 0x5F || v == 0x2E || v == 0x7E -> append(v.toChar())
                    else -> append('%').append(hex2(v))
                }
            }
        }
    }

    /** 反斜杠转义：反斜杠 / 引号 / 换行 / 制表 / 回车加反斜杠前缀。 */
    fun encodeBackslash(text: String): String = buildString {
        for (cp in codepoints(text)) {
            when (cp) {
                '\\'.code -> append("\\\\")
                '"'.code -> append("\\\"")
                '\''.code -> append("\\'")
                '\n'.code -> append("\\n")
                '\t'.code -> append("\\t")
                '\r'.code -> append("\\r")
                else -> append(String(Character.toChars(cp)))
            }
        }
    }

    // ---- 内部支路 ----

    private fun decodeBackslash(
        text: String,
        invalid: MutableList<String>,
        tokens: MutableList<EscapeToken2>,
    ): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            if (text[i] != '\\') {
                out.append(text[i])
                i++
                continue
            }
            if (i + 1 >= text.length) {
                invalid.add("\\")
                out.append('\\')
                i++
                continue
            }
            val next = text[i + 1]
            when (next) {
                'n' -> { out.append('\n'); tokens.add(token("\\n", "\n", EscapeKind2.BACKSLASH)); i += 2 }
                't' -> { out.append('\t'); tokens.add(token("\\t", "\t", EscapeKind2.BACKSLASH)); i += 2 }
                'r' -> { out.append('\r'); tokens.add(token("\\r", "\r", EscapeKind2.BACKSLASH)); i += 2 }
                '\\' -> { out.append('\\'); tokens.add(token("\\\\", "\\", EscapeKind2.BACKSLASH)); i += 2 }
                '"' -> { out.append('"'); tokens.add(token("\\\"", "\"", EscapeKind2.BACKSLASH)); i += 2 }
                '\'' -> { out.append('\''); tokens.add(token("\\'", "'", EscapeKind2.BACKSLASH)); i += 2 }
                'u' -> {
                    if (i + 5 < text.length) {
                        val hex = text.substring(i + 2, i + 6)
                        val cp = hexToInt(hex)
                        if (cp != null && cp in 0..0x10FFFF) {
                            out.append(String(Character.toChars(cp)))
                            tokens.add(token(text.substring(i, i + 6), String(Character.toChars(cp)), EscapeKind2.BACKSLASH))
                            i += 6
                        } else {
                            val seq = text.substring(i, i + 6)
                            invalid.add(seq)
                            out.append(seq)
                            i += 6
                        }
                    } else {
                        val seq = text.substring(i)
                        invalid.add(seq)
                        out.append(seq)
                        i = text.length
                    }
                }
                else -> {
                    val seq = "\\" + next
                    invalid.add(seq)
                    out.append('\\').append(next)
                    i += 2
                }
            }
        }
        return out.toString()
    }

    private fun decodePercent(
        text: String,
        invalid: MutableList<String>,
        tokens: MutableList<EscapeToken2>,
    ): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            if (text[i] != '%') {
                out.append(text[i])
                i++
                continue
            }
            if (i + 2 >= text.length || !isHex(text[i + 1]) || !isHex(text[i + 2])) {
                val end = minOf(i + 3, text.length)
                val seq = text.substring(i, end)
                invalid.add(seq)
                out.append(seq)
                i = end
                continue
            }
            val bytes = ArrayList<Byte>()
            var j = i
            while (j + 2 < text.length && text[j] == '%' && isHex(text[j + 1]) && isHex(text[j + 2])) {
                val hi = hexDigit(text[j + 1]) ?: 0
                val lo = hexDigit(text[j + 2]) ?: 0
                bytes.add(((hi shl 4) or lo).toByte())
                j += 3
            }
            val decoded = bytes.toByteArray().toString(Charsets.UTF_8)
            val clamped = decoded.contains('\uFFFD')
            tokens.add(
                EscapeToken2(
                    source = text.substring(i, j),
                    decoded = decoded,
                    kind = EscapeKind2.PERCENT,
                    mark = if (clamped) EscapeMark2.CLAMPED else EscapeMark2.PLAIN,
                ),
            )
            out.append(decoded)
            i = j
        }
        return out.toString()
    }

    private fun decodeHtml(
        text: String,
        invalid: MutableList<String>,
        tokens: MutableList<EscapeToken2>,
    ): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            if (text[i] != '&') {
                out.append(text[i])
                i++
                continue
            }
            val semi = text.indexOf(';', i + 1)
            if (semi == -1 || semi - i > 16) {
                out.append(text[i])
                i++
                continue
            }
            val body = text.substring(i + 1, semi)
            val entity = text.substring(i, semi + 1)
            val decoded: String? = when {
                body.startsWith("#x") || body.startsWith("#X") ->
                    hexToInt(body.substring(2))?.let { cp ->
                        if (cp in 0..0x10FFFF) String(Character.toChars(cp)) else null
                    }
                body.startsWith("#") ->
                    body.substring(1).toIntOrNull()?.let { cp ->
                        if (cp in 0..0x10FFFF) String(Character.toChars(cp)) else null
                    }
                else -> namedEntities[body]
            }
            if (decoded != null) {
                tokens.add(token(entity, decoded, EscapeKind2.HTML_ENTITY))
                out.append(decoded)
            } else {
                invalid.add(entity)
                out.append(entity)
            }
            i = semi + 1
        }
        return out.toString()
    }

    private fun token(source: String, decoded: String, kind: EscapeKind2): EscapeToken2 =
        EscapeToken2(source, decoded, kind, EscapeMark2.PLAIN)

    private fun codepoints(text: String): List<Int> {
        val out = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            out.add(cp)
            i += Character.charCount(cp)
        }
        return out
    }

    private fun isHex(ch: Char): Boolean = hexDigit(ch) != null

    private fun hexDigit(ch: Char): Int? = when (ch) {
        in '0'..'9' -> ch - '0'
        in 'a'..'f' -> ch - 'a' + 10
        in 'A'..'F' -> ch - 'A' + 10
        else -> null
    }

    private fun hexToInt(hex: String): Int? {
        if (hex.isEmpty()) return null
        var v = 0
        for (ch in hex) {
            val d = hexDigit(ch) ?: return null
            v = v * 16 + d
        }
        return v
    }

    private fun hex2(value: Int): String {
        val hi = (value ushr 4) and 0x0F
        val lo = value and 0x0F
        return "${hexChar(hi)}${hexChar(lo)}"
    }

    private fun hexChar(d: Int): Char = when (d) {
        in 0..9 -> ('0' + d)
        else -> ('A' + d - 10)
    }
}
