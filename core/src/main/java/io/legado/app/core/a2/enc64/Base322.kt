package io.legado.app.core.a2.enc64

/**
 * Base32 编码内核（RFC 4648 大写字母 + 数字 2-7，纯算：无 IO / 流 / 线程 / 可变全局）。
 *
 * 5 字节一组压成 8 个 5-bit 字符，不足组按 RFC 4648 补 '='；
 * 本层自行按位分组算码，解码先校验字符集与填充个数，非法回执空字节。
 */
object Base322 {

    /** RFC 4648 Base32 字母表。 */
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /** 解码允许的填充个数：0 / 1 / 3 / 4 / 6。 */
    private val ALLOWED_PAD = intArrayOf(0, 1, 3, 4, 6)

    /** 编码 [bytes]；空输入回执空串并标 ASSUMED。 */
    fun encode(bytes: ByteArray): Encoded2 {
        if (bytes.isEmpty()) return Encoded2("", EncMark2.ASSUMED)
        val out = StringBuilder()
        var i = 0
        while (i < bytes.size) {
            val end = minOf(i + 5, bytes.size)
            var bitBuf = 0L
            var bitLen = 0
            for (k in i until end) {
                bitBuf = (bitBuf shl 8) or (bytes[k].toInt() and 0xFF).toLong()
                bitLen += 8
            }
            val groups = (bitLen + 4) / 5
            for (g in 0 until 8) {
                if (g < groups) {
                    val shift = bitLen - (g + 1) * 5
                    val v = if (shift >= 0) {
                        ((bitBuf ushr shift) and 0x1F).toInt()
                    } else {
                        ((bitBuf shl -shift) and 0x1F).toInt()
                    }
                    out.append(ALPHABET[v])
                } else {
                    out.append('=')
                }
            }
            i = end
        }
        return Encoded2(out.toString(), EncMark2.PLAIN)
    }

    /** 解码 [text]；字母表外字符 / 填充个数越界回执空字节并标 INVALID。 */
    fun decode(text: String): Decoded2 {
        if (text.isEmpty()) return Decoded2(ByteArray(0), EncMark2.ASSUMED)
        if (text.length % 8 != 0) return Decoded2(ByteArray(0), EncMark2.INVALID)
        val pad = trailingPad(text)
        if (pad !in ALLOWED_PAD) return Decoded2(ByteArray(0), EncMark2.INVALID)
        val clean = text.substring(0, text.length - pad)
        val values = ArrayList<Int>(clean.length)
        for (ch in clean) {
            val idx = ALPHABET.indexOf(ch)
            if (idx < 0) return Decoded2(ByteArray(0), EncMark2.INVALID)
            values.add(idx)
        }
        val out = ArrayList<Byte>()
        var i = 0
        while (i < values.size) {
            val end = minOf(i + 8, values.size)
            var buf = 0L
            var bits = 0
            for (k in i until end) {
                buf = (buf shl 5) or values[k].toLong()
                bits += 5
            }
            val bytes = bits / 8
            for (b in 0 until bytes) {
                out.add(((buf ushr (bits - 8 * (b + 1))) and 0xFF).toByte())
            }
            i = end
        }
        return Decoded2(out.toByteArray(), EncMark2.PLAIN)
    }

    /** 尾随 '=' 个数；'=' 出现在中间返回 -1 判非法。 */
    private fun trailingPad(text: String): Int {
        var pad = 0
        for (k in text.indices.reversed()) {
            if (text[k] == '=') pad++ else break
        }
        if (pad > 0 && text.indexOf('=') != text.length - pad) return -1
        return pad
    }
}
