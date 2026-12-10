package io.legado.app.core.charset.score

/**
 * UTF-16 字节序打分：依据零字节落在奇数位/偶数位的比例判断 LE/BE。
 */
object Utf16Scorer {

    /**
     * littleEndian=true 时零字节应在奇数位（LE 高位零）；false 时应在偶数位（BE 高位零）。
     * 返回期望位次的零字节 / 全部零字节，区间 0f..1f；无零字节时回 0f。
     */
    fun score(bytes: ByteArray, littleEndian: Boolean): Float {
        val n = bytes.size
        if (n == 0) return 0f

        var zeroCount = 0
        var parityHit = 0
        for (i in 0 until n) {
            if (bytes[i].toInt() == 0) { // 零字节是 UTF-16 富 ASCII 文本的主要特征
                zeroCount++
                val expectOdd = littleEndian // LE 高位零落奇数位；BE 高位零落偶数位
                if ((i % 2 == 1) == expectOdd) parityHit++
            }
        }
        if (zeroCount == 0) return 0f // 无零字节不构成 UTF-16 证据，回 0f
        return parityHit.toFloat() / zeroCount
    }
}
