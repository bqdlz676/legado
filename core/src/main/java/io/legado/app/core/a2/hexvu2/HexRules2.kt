package io.legado.app.core.a2.hexvu2

/** 十六进制数码字符表（大写，下标即数码值）。 */
const val HEX_DIGITS: String = "0123456789ABCDEF"

/**
 * 单字符 → 十六进制数码值 0..15；非法字符返回 -1。
 * 同时收小写 a-f 与大写 A-F，解码口径大小写不敏感。
 */
fun digitValue(c: Char): Int = when (c) {
    in '0'..'9' -> c.code - '0'.code
    in 'a'..'f' -> c.code - 'a'.code + 10
    in 'A'..'F' -> c.code - 'A'.code + 10
    else -> -1
}

/** 数码值 → 大写十六进制字符；越界返回 `?` 占位，不抛异常。 */
fun digitChar(value: Int): Char {
    if (value < 0 || value > 15) return '?'
    return HEX_DIGITS[value]
}

/**
 * 是否为允许的数码间分隔符：空格、制表、换行、回车、连字符、冒号。
 * 解码时按 [HexCore2.parse] 的放行口径决定是否剔除。
 */
fun isSeparator(c: Char): Boolean =
    c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '-' || c == ':'

/** 单字节 → 两位大写十六进制串（高位在前），前导零保留。 */
fun byteToHexPair(b: Int): String =
    "" + digitChar((b ushr 4) and 0x0F) + digitChar(b and 0x0F)
