package io.legado.app.core.a2.wire2

/** Unicode 替换符 U+FFFD：非法序列统一替换成它，下游可见解码缺口而不是乱码续接。 */
private const val REPLACEMENT = '�'

/**
 * 一次 UTF-8 解码的不可变结果。
 * @param text 解码后的字符串；非法序列已被替换符替换。
 * @param replaced 被替换的非法序列个数；连续坏字节各算一次，便于统计脏数据占比。
 * @param wellFormed 整段是否合法；true 时 [replaced] 恒 0。
 */
data class DecodedText(val text: String, val replaced: Int, val wellFormed: Boolean)

/**
 * 字节与字符串编解码：编码走标准 UTF-8；解码手工校验序列形态，非法序列替换并计数。
 * 为什么不用运行时默认解码一把梭：默认替换不告知坏了几处，上层无法对脏流做降级；
 * 逐字节校验才能把 replaced 计数留成可消费的统计字段。
 */
object WireCodec {

    /** 字符串编 UTF-8 字节；标准库实现，本层只做出口封装。 */
    fun encode(text: String): ByteArray = text.toByteArray(Charsets.UTF_8)

    /**
     * 解码一段字节。空字节串返回空文本、零替换。
     * 校验面：续接字节形态、过短编码（overlong）、代理区、超平面上限，四类坏序列都替换。
     */
    fun decode(bytes: ByteArray): DecodedText {
        val builder = StringBuilder()
        var replaced = 0
        var i = 0
        val n = bytes.size
        while (i < n) {
            val lead = bytes[i].toInt() and 0xFF
            when {
                lead < 0x80 -> {
                    builder.append(lead.toChar())
                    i++
                }
                lead and 0xE0 == 0xC0 -> i += decodeMulti(bytes, i, 2, lead, 0x80, builder) { replaced += 1 }
                lead and 0xF0 == 0xE0 -> i += decodeMulti(bytes, i, 3, lead, 0x800, builder) { replaced += 1 }
                lead and 0xF8 == 0xF0 -> i += decodeMulti(bytes, i, 4, lead, 0x10000, builder) { replaced += 1 }
                else -> {
                    builder.append(REPLACEMENT)
                    replaced++
                    i++
                }
            }
        }
        return DecodedText(builder.toString(), replaced, replaced == 0)
    }

    /**
     * 解一段多字节序列；返回本次消费的字节数（坏序列按 1 字节前进，避免卡死在同一位置）。
     * @param minCodePoint 该序列长度允许的最小码点；低于它属 overlong 编码，判坏。
     */
    private fun decodeMulti(
        bytes: ByteArray,
        offset: Int,
        length: Int,
        lead: Int,
        minCodePoint: Int,
        builder: StringBuilder,
        onReplaced: () -> Unit,
    ): Int {
        val continuations = length - 1
        if (offset + length > bytes.size) {
            onReplaced()
            builder.append(REPLACEMENT)
            return 1
        }
        var codePoint = lead and maskFor(length)
        for (k in 1..continuations) {
            val cont = bytes[offset + k].toInt() and 0xFF
            if (cont and 0xC0 != 0x80) {
                onReplaced()
                builder.append(REPLACEMENT)
                return 1
            }
            codePoint = (codePoint shl 6) or (cont and 0x3F)
        }
        val bad = codePoint < minCodePoint ||
            codePoint in 0xD800..0xDFFF ||
            codePoint > 0x10FFFF
        if (bad) {
            onReplaced()
            builder.append(REPLACEMENT)
            return length
        }
        builder.appendCodePoint(codePoint)
        return length
    }

    private fun maskFor(length: Int): Int = when (length) {
        2 -> 0x1F
        3 -> 0x0F
        else -> 0x07
    }
}
