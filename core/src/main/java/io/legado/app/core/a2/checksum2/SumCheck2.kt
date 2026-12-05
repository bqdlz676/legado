package io.legado.app.core.a2.checksum2

/**
 * 累加校验内核（纯算：只吃 ByteArray，无 IO / 流 / 线程 / 可变全局）。
 *
 * 三种轻量口径：sum8 字节和模 256、sum16 字节和模 65536、xor8 逐字节异或；
 * 供排版缓存、分片对账等场景做快速粗校验，不替代 CRC32 / Adler-32。
 */
object SumCheck2 {

    /** 字节和模 256；空输入回执 0 并标 ASSUMED。 */
    fun sum8(bytes: ByteArray): SumRead2 {
        if (bytes.isEmpty()) return SumRead2(0, ChecksumMark2.ASSUMED)
        var s = 0
        for (x in bytes) s += x.toInt() and 0xFF
        return SumRead2(s and 0xFF, ChecksumMark2.PLAIN)
    }

    /** 字节和模 65536；空输入回执 0 并标 ASSUMED。 */
    fun sum16(bytes: ByteArray): SumRead2 {
        if (bytes.isEmpty()) return SumRead2(0, ChecksumMark2.ASSUMED)
        var s = 0
        for (x in bytes) s += x.toInt() and 0xFF
        return SumRead2(s and 0xFFFF, ChecksumMark2.PLAIN)
    }

    /** 逐字节异或；空输入回执 0 并标 ASSUMED。 */
    fun xor8(bytes: ByteArray): SumRead2 {
        if (bytes.isEmpty()) return SumRead2(0, ChecksumMark2.ASSUMED)
        var x = 0
        for (b in bytes) x = x xor (b.toInt() and 0xFF)
        return SumRead2(x, ChecksumMark2.PLAIN)
    }
}
