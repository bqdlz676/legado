package io.legado.app.core.a2.enc64

/**
 * Base64 编码内核（纯算：只吃 ByteArray / String，无 IO / 流 / 线程 / 可变全局）。
 *
 * 字母表：STANDARD 末两位 '+' '/'；URL_SAFE 末两位 '-' '_'；填充符 '='。
 * 本层自行按 6-bit 分组算码，不调 `java.util.Base64`；解码先校验字符集与填充，非法回执空字节。
 */
object Base642 {

    private const val STANDARD = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private const val URL_SAFE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private fun alphabet(variant: EncVariant2): String =
        if (variant == EncVariant2.URL_SAFE) URL_SAFE else STANDARD

    /** 编码 [bytes]；空输入回执空串并标 ASSUMED。 */
    fun encode(bytes: ByteArray, variant: EncVariant2): Encoded2 {
        if (bytes.isEmpty()) return Encoded2("", EncMark2.ASSUMED)
        val alpha = alphabet(variant)
        val out = StringBuilder()
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val has1 = i + 1 < bytes.size
            val has2 = i + 2 < bytes.size
            val b1 = if (has1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (has2) bytes[i + 2].toInt() and 0xFF else 0
            out.append(alpha[b0 ushr 2])
            out.append(alpha[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (has1) {
                out.append(alpha[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
                if (has2) out.append(alpha[b2 and 0x3F]) else out.append('=')
            } else {
                out.append('=')
                out.append('=')
            }
            i += 3
        }
        return Encoded2(out.toString(), EncMark2.PLAIN)
    }

    /** 解码 [text]；非法字符 / 填充残缺回执空字节并标 INVALID。 */
    fun decode(text: String, variant: EncVariant2): Decoded2 {
        if (text.isEmpty()) return Decoded2(ByteArray(0), EncMark2.ASSUMED)
        if (text.length % 4 != 0) return Decoded2(ByteArray(0), EncMark2.INVALID)
        val pad = trailingPad(text)
        if (pad < 0 || pad > 2) return Decoded2(ByteArray(0), EncMark2.INVALID)
        val alpha = alphabet(variant)
        val clean = text.substring(0, text.length - pad)
        val values = ArrayList<Int>(clean.length)
        for (ch in clean) {
            val idx = alpha.indexOf(ch)
            if (idx < 0) return Decoded2(ByteArray(0), EncMark2.INVALID)
            values.add(idx)
        }
        val out = ArrayList<Byte>()
        var i = 0
        while (i + 1 < values.size) {
            val v0 = values[i]
            val v1 = values[i + 1]
            out.add(((v0 shl 2) or (v1 ushr 4)).toByte())
            if (i + 2 < values.size) {
                val v2 = values[i + 2]
                out.add((((v1 and 0x0F) shl 4) or (v2 ushr 2)).toByte())
                if (i + 3 < values.size) {
                    val v3 = values[i + 3]
                    out.add((((v2 and 0x03) shl 6) or v3).toByte())
                }
            }
            i += 4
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
