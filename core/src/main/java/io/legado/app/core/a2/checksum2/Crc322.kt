package io.legado.app.core.a2.checksum2

/**
 * CRC32 查表内核（纯算：只吃 ByteArray，无 IO / 流 / 线程 / 可变全局）。
 *
 * 多项式：反射式 0xEDB88320（IEEE 802.3，zlib / PNG / 以太网同口径）；
 * 查表在对象初始化时一次性构建为不可变 IntArray，运行期只读取表项，不调 `java.util.zip.CRC32`。
 */
object Crc322 {

    /** 反射多项式，表项生成与移位异或均按此口径；非正十六进制字面量，用 val 承载不可变位模式。 */
    private val POLY: Int = 0xEDB88320.toInt()

    /** 256 项查表；val 初始化后不可变，非可变全局。 */
    private val table: IntArray = IntArray(256) { i ->
        var c = i
        repeat(8) {
            c = if (c and 1 != 0) POLY xor (c ushr 1) else c ushr 1
        }
        c
    }

    /** 计算 CRC32；空输入回执基线 0 并标 ASSUMED。 */
    fun compute(bytes: ByteArray): Crc32Read2 {
        if (bytes.isEmpty()) return Crc32Read2(0L, ChecksumMark2.ASSUMED)
        var crc = 0xFFFFFFFF.toInt()
        for (b in bytes) {
            val idx = (crc xor b.toInt()) and 0xFF
            crc = table[idx] xor (crc ushr 8)
        }
        val value = (crc xor 0xFFFFFFFF.toInt()).toLong() and 0xFFFFFFFFL
        return Crc32Read2(value, ChecksumMark2.PLAIN)
    }
}
