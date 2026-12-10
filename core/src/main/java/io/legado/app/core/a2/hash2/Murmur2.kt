package io.legado.app.core.a2.hash2

/**
 * MurmurHash3 x86_32 变体散列（确定性第二路备用哈希）。
 *
 * 内部按 Long 做位旋转与乘加，出口 [toInt] 保留 32 位有符号位模式；字节口径为 UTF-8，
 * 与测试侧独立 Python 实现逐位对齐。种子可换：不同种子给出不同散列分布，供双重哈希拉开两路位置。
 */
object Murmur2 {

    private const val C1 = 0xcc9e2d51L
    private const val C2 = 0x1b873593L
    private const val MASK = 0xFFFFFFFFL

    /** 计算 32 位 MurmurHash3 变体；空串在 seed=0 下返回 0。 */
    fun hash32(text: String, seed: Int = 0): Int {
        val bytes = text.encodeToByteArray()
        var h = seed.toLong() and MASK
        val n = bytes.size
        val rounded = (n / 4) * 4

        var i = 0
        while (i < rounded) {
            var k = (bytes[i].toLong() and MASK) or
                ((bytes[i + 1].toLong() and MASK) shl 8) or
                ((bytes[i + 2].toLong() and MASK) shl 16) or
                ((bytes[i + 3].toLong() and MASK) shl 24)
            k = (k * C1) and MASK
            k = ((k shl 15) or (k ushr 17)) and MASK
            k = (k * C2) and MASK
            h = h xor k
            h = ((h shl 13) or (h ushr 19)) and MASK
            h = (h * 5 + 0xe6546b64L) and MASK
            i += 4
        }

        var k = 0L
        if (n - rounded >= 3) k = k xor ((bytes[rounded + 2].toLong() and MASK) shl 16)
        if (n - rounded >= 2) k = k xor ((bytes[rounded + 1].toLong() and MASK) shl 8)
        if (n - rounded >= 1) {
            k = k xor (bytes[rounded].toLong() and MASK)
            k = (k * C1) and MASK
            k = ((k shl 15) or (k ushr 17)) and MASK
            k = (k * C2) and MASK
            h = h xor k
        }

        h = h xor n.toLong()
        h = h xor (h ushr 16); h = (h * 0x85ebca6bL) and MASK
        h = h xor (h ushr 13); h = (h * 0xc2b2ae35L) and MASK
        h = h xor (h ushr 16)
        return h.toInt()
    }
}
