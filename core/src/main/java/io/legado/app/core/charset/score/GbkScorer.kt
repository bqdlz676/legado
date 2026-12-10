package io.legado.app.core.charset.score

/**
 * GBK 双字节合法性打分：首字节 0x81..0xFE、次字节 0x40..0xFE 的成对合法占比。
 */
object GbkScorer {

    /**
     * 返回合法双字节对 / 高位首字节数，区间 0f..1f；无高位首字节时回 0f。
     * ASCII 字节不计入分母，避免纯英文文本在 GBK 项下拿到中性高分。
     */
    fun score(bytes: ByteArray): Float {
        val n = bytes.size
        if (n == 0) return 0f

        var leadCount = 0
        var validPair = 0
        var i = 0
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            if (b in 0x81..0xFE) { // GBK 首字节区段
                leadCount++
                if (i + 1 < n) {
                    val c = bytes[i + 1].toInt() and 0xFF
                    if (c in 0x40..0xFE) { // 次字节合法区段，成对消费两个字节
                        validPair++
                        i += 2
                        continue
                    }
                }
            }
            i++
        }
        if (leadCount == 0) return 0f // 无高位首字节不打中性分，交由 ASCII/UTF-8 打分区分
        return validPair.toFloat() / leadCount
    }
}
