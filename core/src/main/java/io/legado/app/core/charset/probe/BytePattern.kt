package io.legado.app.core.charset.probe

/**
 * 字节形态统计：统计高位字节占比，用于区分单字节文本与多字节文本。
 */
object BytePattern {

    /**
     * 返回 >=0x80 的字节占比，区间 0f..1f；空数组回 0f。
     * 比较前做 0xFF 掩码，避免有符号字节被误判为负数高位。
     */
    fun highByteRatio(bytes: ByteArray): Float {
        if (bytes.isEmpty()) return 0f // 空样本占比无定义，回 0f 防除零

        var high = 0
        for (b in bytes) {
            if ((b.toInt() and 0xFF) >= 0x80) high++
        }
        return high.toFloat() / bytes.size
    }
}
