package io.legado.app.core.charset.probe

/**
 * UTF-8 字节模式合法性校验：按首字节位模式逐段判定，返回合法字节占比。
 * 只做模式匹配，不引入 java.nio.charset 解码。
 */
object Utf8Validator {

    // 续字节固定为 10xxxxxx，落在 0x80..0xBF；首字节区间据此划分序列长度
    private fun isContinuation(b: Byte): Boolean {
        val v = b.toInt() and 0xFF
        return v in 0x80..0xBF
    }

    /**
     * 返回合法字节数 / 总字节数，区间 0f..1f；空数组回 0f，避免除零。
     * 截断在缓冲区边界的多字节序列：续字节缺失时当前首字节计为非法，前进一字节继续扫描。
     */
    fun validRatio(bytes: ByteArray): Float {
        val n = bytes.size
        if (n == 0) return 0f // 空样本无可比字节，回 0f

        var valid = 0
        var i = 0
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            when {
                b <= 0x7F -> { // ASCII 单字节恒合法
                    valid++
                    i++
                }
                b in 0xC2..0xDF -> { // 两字节序列；0xC0/0xC1 为超长编码非法，故下限 C2
                    if (i + 1 < n && isContinuation(bytes[i + 1])) {
                        valid += 2
                        i += 2
                    } else {
                        i++
                    }
                }
                b in 0xE0..0xEF -> { // 三字节序列，需两个续字节，缺一即当前首字节非法
                    if (i + 2 < n && isContinuation(bytes[i + 1]) && isContinuation(bytes[i + 2])) {
                        valid += 3
                        i += 3
                    } else {
                        i++
                    }
                }
                b in 0xF0..0xF7 -> { // 四字节序列，需三个续字节
                    if (i + 3 < n && isContinuation(bytes[i + 1]) &&
                        isContinuation(bytes[i + 2]) && isContinuation(bytes[i + 3])) {
                        valid += 4
                        i += 4
                    } else {
                        i++
                    }
                }
                else -> i++ // 独立续字节或 0xF8..0xFF 非法首字节，计为无效
            }
        }
        return valid.toFloat() / n
    }
}
