package io.legado.app.core.a2.isbn2

/** 标号提示：原文显式写了 ISBN / ISSN，或未写。 */
enum class IsbnLabelHint2 { ISBN, ISSN, NONE }

/** 归一中间件：剥离标号后的字符序列，以及是否发生过钳制替换。 */
data class Normalized2(val digits: String, val clamped: Boolean)

/**
 * 著录串归一辅助件：标号剥离、全角转半角、分隔符清除、大小写归并、校验位推算。
 *
 * 为什么归一与校验分开：同一条串会被多处重放（著录录入、馆藏比对、导出），
 * 归一规则只实现一次，避免每个调用点各自补一版全角清洗造成口径漂移。
 */
object IsbnNormalize2 {

    /** 剥离标号：识别开头的 ISBN / ISSN 字样及其后的冒号、空格。 */
    fun detectLabel(raw: String): IsbnLabelHint2 {
        val head = raw.trimStart()
        return when {
            head.startsWith("ISSN", ignoreCase = true) -> IsbnLabelHint2.ISSN
            head.startsWith("ISBN", ignoreCase = true) -> IsbnLabelHint2.ISBN
            else -> IsbnLabelHint2.NONE
        }
    }

    /**
     * 归一字符序列：全角数字转半角、小写 x 提为大写、去掉常见分隔符。
     * @return 归一结果；[Normalized2.clamped] 为 true 表示原串经过钳制而非原样有效。
     */
    fun normalize(raw: String): Normalized2 {
        val label = detectLabel(raw)
        val head = raw.trimStart()
        val body = when (label) {
            IsbnLabelHint2.ISSN -> if (head.startsWith("ISSN", true)) head.substring(4) else head
            IsbnLabelHint2.ISBN -> if (head.startsWith("ISBN", true)) head.substring(4) else head
            IsbnLabelHint2.NONE -> head
        }.trim().removePrefix(":").trim()

        val out = StringBuilder(body.length)
        var clamped = false
        for (ch in body) {
            when {
                ch in '０'..'９' -> {
                    out.append('0' + (ch - '０'))
                    clamped = true
                }
                ch == '-' || ch == '－' || ch == ' ' || ch == '·' || ch == '_' || ch == '\u3000' -> {
                    clamped = true
                }
                ch == 'x' -> {
                    out.append('X')
                    clamped = true
                }
                else -> out.append(ch)
            }
        }
        return Normalized2(out.toString(), clamped)
    }

    /**
     * 前缀归一：ISBN-13 取前三位 EAN；ISBN-10 挂接 978；ISSN 固定标记。
     * 前缀只做挂接与留痕，不替代校验位核验。
     */
    fun prefixOf(format: IsbnFormat2, digits: String): String = when (format) {
        IsbnFormat2.ISBN13 -> if (digits.length >= 3) digits.substring(0, 3) else ""
        IsbnFormat2.ISBN10 -> "978"
        IsbnFormat2.ISSN -> "ISSN"
        IsbnFormat2.UNKNOWN -> ""
    }

    /** ISBN-10 前 9 位推算校验位；加权 10..1，模 11，余数 10 记 X。 */
    fun checkDigitIsbn10(first9: String): Char {
        val sum = first9.foldIndexed(0) { i, acc, d -> acc + (d - '0') * (10 - i) }
        val rem = (11 - sum % 11) % 11
        return if (rem == 10) 'X' else rem.digitToChar()
    }

    /** ISBN-13 前 12 位推算校验位；权重 1/3 交替，模 10。 */
    fun checkDigitIsbn13(first12: String): Char {
        val sum = first12.foldIndexed(0) { i, acc, d -> acc + (d - '0') * (if (i % 2 == 0) 1 else 3) }
        val rem = (10 - sum % 10) % 10
        return rem.digitToChar()
    }

    /** ISSN 前 7 位推算校验位；权重 8..1，模 11，余数 10 记 X。 */
    fun checkDigitIssn(first7: String): Char {
        val sum = first7.foldIndexed(0) { i, acc, d -> acc + (d - '0') * (8 - i) }
        val rem = (11 - sum % 11) % 11
        return if (rem == 10) 'X' else rem.digitToChar()
    }

    /**
     * ISBN-10 转 ISBN-13：前挂 978，保留前 9 位，重算第 13 位校验位。
     * 输入非 10 位规范 ISBN-10 串时返回 null。
     */
    fun toIsbn13FromIsbn10(digits10: String): String? {
        if (digits10.length != 10) return null
        if (!digits10.substring(0, 9).all { it.isDigit() }) return null
        val base = "978" + digits10.substring(0, 9)
        return base + checkDigitIsbn13(base)
    }
}
