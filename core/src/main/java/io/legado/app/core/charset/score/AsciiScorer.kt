package io.legado.app.core.charset.score

/**
 * ASCII 纯度打分：0x7F 及以下字节占比。
 */
object AsciiScorer {

    /**
     * 纯 ASCII 文本回 1f；混入高位字节按占比扣分；空数组回 0f。
     */
    fun score(bytes: ByteArray): Float {
        if (bytes.isEmpty()) return 0f // 空文本不给满分，避免空样本被误判为纯 ASCII

        var ascii = 0
        for (b in bytes) {
            if ((b.toInt() and 0xFF) <= 0x7F) ascii++ // 0x7F 及以下为 ASCII 可打印/控制区间
        }
        return ascii.toFloat() / bytes.size
    }
}
