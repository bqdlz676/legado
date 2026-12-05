package io.legado.app.core.a2.baseconv2

/** 允许的最小进制。 */
const val MIN_RADIX: Int = 2

/** 允许的最大进制（数码表 0-9 + A-Z）。 */
const val MAX_RADIX: Int = 36

/** 进制数码表，下标即数码值，输出一律大写。 */
const val RADIX_DIGITS: String = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"

/** 进制是否落在 2..36 闭区间。 */
fun isValidRadix(radix: Int): Boolean = radix in MIN_RADIX..MAX_RADIX

/**
 * 单字符 → 数码值 0..35；非法字符返回 -1。
 * 同时收小写 a-z 与大写 A-Z，解析口径大小写不敏感。
 */
fun digitValue(c: Char): Int = when (c) {
    in '0'..'9' -> c.code - '0'.code
    in 'a'..'z' -> c.code - 'a'.code + 10
    in 'A'..'Z' -> c.code - 'A'.code + 10
    else -> -1
}

/** 数码值 → 进制字符；越界返回 `?` 占位，不抛异常。 */
fun digitChar(value: Int): Char {
    if (value < 0 || value >= RADIX_DIGITS.length) return '?'
    return RADIX_DIGITS[value]
}

/** 进制越界夹取：小于 2 归 2，大于 36 归 36，区间内原样返回。 */
fun clampRadix(radix: Int): Int = when {
    radix < MIN_RADIX -> MIN_RADIX
    radix > MAX_RADIX -> MAX_RADIX
    else -> radix
}
