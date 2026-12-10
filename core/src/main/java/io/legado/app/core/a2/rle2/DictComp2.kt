package io.legado.app.core.a2.rle2

/**
 * 字典替换辅助内核（纯算）：出现频次达阈值的字节收进字典，正文以字典下标替换；
 * 未入字典字节走转义符 [ESC] 后跟原字节。
 *
 * 格式：首字节字典长度 N，随后 N 个字典字面量（下标即 token）；正文逐字节，命中字典写下标，
 * 未命中写 ESC + 字面量。字典下标空间 0..[MAX_TOKENS]，ESC 预留 0xFF 不分配 token。
 */
object DictComp2 {

    /** 转义符：正文遇到它表示下一字节是未入字典的字面量。 */
    private const val ESC: Int = 0xFF

    /** 字典 token 上限：保留 ESC 不占用下标空间。 */
    private const val MAX_TOKENS = 255

    /** 入字典频次阈值：出现 ≥2 次才值得用下标替换，单次字面量替换反而更费字节。 */
    private const val FREQ_THRESHOLD = 2

    /** 字典替换压缩；空输入标 ASSUMED；候选超上限截断标 CLAMPED。 */
    fun compress(bytes: ByteArray): CompressOut2 {
        if (bytes.isEmpty()) {
            return CompressOut2("DICT", ByteArray(0), 0, 0, 1.0, false, CompMark2.ASSUMED)
        }
        val freq = HashMap<Byte, Int>()
        bytes.forEach { freq[it] = (freq[it] ?: 0) + 1 }
        val candidates = freq.filterValues { it >= FREQ_THRESHOLD }.keys
        val clamped = candidates.size > MAX_TOKENS
        val dict = candidates.take(MAX_TOKENS)
        val tokenOf = HashMap<Byte, Int>()
        dict.forEachIndexed { index, b -> tokenOf[b] = index }

        val out = ArrayList<Byte>()
        out.add(dict.size.toByte())
        dict.forEach { out.add(it) }
        bytes.forEach { b ->
            val token = tokenOf[b]
            if (token != null) {
                out.add(token.toByte())
            } else {
                out.add(ESC.toByte())
                out.add(b)
            }
        }
        val compressed = out.toByteArray()
        val ratio = compressed.size.toDouble() / bytes.size
        // 字典口径：存在频次达标的入字典候选即可替换标记可压；实际体积增减由 compressedSize/ratio 另报。
        val dictUsable = dict.isNotEmpty()
        return CompressOut2(
            kind = "DICT",
            bytes = compressed,
            originalSize = bytes.size,
            compressedSize = compressed.size,
            ratio = ratio,
            compressible = dictUsable,
            mark = if (clamped) CompMark2.CLAMPED else CompMark2.PLAIN,
        )
    }

    /** 字典替换解压；坏流（转义符缺尾字节）就地截断，不抛异常。 */
    fun decompress(bytes: ByteArray): ByteArray {
        if (bytes.isEmpty()) return ByteArray(0)
        var i = 0
        val dictLen = bytes[i].toInt() and 0xFF
        i++
        val dict = ArrayList<Byte>()
        repeat(dictLen) {
            if (i >= bytes.size) return@repeat
            dict.add(bytes[i])
            i++
        }
        val out = ArrayList<Byte>()
        while (i < bytes.size) {
            val head = bytes[i].toInt() and 0xFF
            if (head == ESC) {
                if (i + 1 >= bytes.size) break
                out.add(bytes[i + 1])
                i += 2
            } else {
                if (head < dict.size) out.add(dict[head])
                i += 1
            }
        }
        return out.toByteArray()
    }
}
