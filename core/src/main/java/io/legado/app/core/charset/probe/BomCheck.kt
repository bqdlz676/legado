package io.legado.app.core.charset.probe

/**
 * BOM 字节前缀探测：只比对前若干字节，不做字符集解码。
 */
object BomCheck {

    // UTF-8 BOM 三字节 EF BB BF；先判三字节，避免被两字节 BOM 模式误吞
    private const val UTF8_BOM_0: Int = 0xEF
    private const val UTF8_BOM_1: Int = 0xBB
    private const val UTF8_BOM_2: Int = 0xBF

    /**
     * 识别 BOM 并返回标准标签；无 BOM 或样本过短时回 null。
     * 入参为 ByteArray，比较前用 0xFF 掩码消除 Kotlin 有符号字节的负数影响。
     */
    fun detect(bytes: ByteArray): String? {
        if (bytes.size < 2) return null // 短于两字节不可能构成 BOM，前置判空防越界

        if (bytes.size >= 3) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            if (b0 == UTF8_BOM_0 && b1 == UTF8_BOM_1 && b2 == UTF8_BOM_2) return "UTF-8"
        }

        val first = bytes[0].toInt() and 0xFF
        val second = bytes[1].toInt() and 0xFF
        if (first == 0xFF && second == 0xFE) return "UTF-16LE" // LE 前缀 FF FE
        if (first == 0xFE && second == 0xFF) return "UTF-16BE" // BE 前缀 FE FF
        return null
    }
}
