package io.legado.app.core.a2.enc64

/**
 * 填充校验内核（纯算：只吃 String，无 IO / 流 / 线程 / 可变全局）。
 *
 * 口径只校验长度模数与填充位置 / 个数，不复校字母表字符（字符归解码件）：
 * Base64 长度须为 4 的倍数，尾随 '=' 个数 0 / 1 / 2；
 * Base32 长度须为 8 的倍数，尾随 '=' 个数 0 / 1 / 3 / 4 / 6；
 * '=' 出现在中间即判 INVALID。
 */
object PaddingCheck2 {

    /** 校验 Base64 填充口径；空串标 ASSUMED。 */
    fun base64(text: String): EncMark2 {
        if (text.isEmpty()) return EncMark2.ASSUMED
        if (text.length % 4 != 0) return EncMark2.INVALID
        val pad = trailingPad(text)
        if (pad < 0 || pad > 2) return EncMark2.INVALID
        return EncMark2.PLAIN
    }

    /** 校验 Base32 填充口径；空串标 ASSUMED。 */
    fun base32(text: String): EncMark2 {
        if (text.isEmpty()) return EncMark2.ASSUMED
        if (text.length % 8 != 0) return EncMark2.INVALID
        val pad = trailingPad(text)
        if (pad !in ALLOWED_B32_PAD) return EncMark2.INVALID
        return EncMark2.PLAIN
    }

    /** Base32 允许的填充个数表。 */
    private val ALLOWED_B32_PAD = intArrayOf(0, 1, 3, 4, 6)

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
