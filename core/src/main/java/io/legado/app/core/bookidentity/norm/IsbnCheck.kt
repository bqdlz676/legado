package io.legado.app.core.bookidentity.norm

/**
 * ISBN 校验与归一：提取 10/13 位数字串并复核校验位，不合法返回 null。
 * 纯算法实现，不调用 IO、时钟或随机源。
 */
object IsbnCheck {

    /** 复核 ISBN-10 校验位：加权和 mod 11 == 0，末位 X 按 10 计。 */
    private fun isValidIsbn10(digits: String): Boolean {
        var sum = 0
        for (i in 0 until 9) {
            sum += (digits[i].code - '0'.code) * (10 - i)
        }
        val check = if (digits[9] == 'X') 10 else digits[9].code - '0'.code
        return (sum + check) % 11 == 0
    }

    /** 复核 ISBN-13 校验位：按位加权交替 1/3，和 mod 10 == 0。 */
    private fun isValidIsbn13(digits: String): Boolean {
        var sum = 0
        for (i in 0 until 12) {
            val weight = if (i % 2 == 0) 1 else 3
            sum += (digits[i].code - '0'.code) * weight
        }
        val check = digits[12].code - '0'.code
        return (sum + check) % 10 == 0
    }

    /**
     * 归一入口：去连字符取数字，仅接受 10/13 位；校验位不合法回 null。
     * 10 位与 13 位不互相转换，保留原始位数便于上层分别比较。
     */
    fun normalize(raw: String): String? {
        if (raw.isBlank()) return null
        val trimmed = raw.trim()
        val sb = StringBuilder(trimmed.length)
        for (ch in trimmed) {
            if (ch.isDigit()) sb.append(ch)
        }
        // X 仅在原始串末位时允许作为 ISBN-10 校验位保留
        val last = trimmed.last()
        val digits = if (last == 'X' || last == 'x') sb.append('X').toString() else sb.toString()
        return when (digits.length) {
            10 -> if (isValidIsbn10(digits)) digits else null
            13 -> if (isValidIsbn13(digits)) digits else null
            else -> null
        }
    }
}
