package io.legado.app.core.backup.model

/**
 * 自实现的 32 位滚动校验（CRC-32，反射多项式 [CRC_POLYNOMIAL]）。
 *
 * 为什么自实现：编排层要求纯 JVM、不引第三方校验库；本算法不依赖 `java.util.zip`，
 * 同一份字节在任何 JVM 实现上算出的值逐位一致，可跨备份版本回源核对。
 * 口径冻结：初值与最终异或均为 32 位全 1，逐字节、每比特右移回绕；改动常数即历史备份
 * 全部不可校验，禁调。
 */
private const val CRC_MASK: Long = 0xFFFFFFFFL

/** CRC-32 反射多项式（IEEE 802.3 标准常数）。 */
private const val CRC_POLYNOMIAL: Long = 0xEDB88320L

/**
 * 计算字节数组的 CRC-32 校验值，返回无符号 32 位范围内的 Long。
 *
 * 空数组按规格约定返回 0；非空时按标准流程：初值全 1 → 逐字节异或进低 8 位 →
 * 每比特按多项式回绕 → 最终异或全 1。
 */
fun crc32(bytes: ByteArray): Long {
    if (bytes.isEmpty()) return 0L
    var crc = CRC_MASK
    for (byte in bytes) {
        crc = crc xor (byte.toLong() and 0xFFL)
        repeat(8) {
            crc = if (crc and 1L == 1L) (crc ushr 1) xor CRC_POLYNOMIAL else crc ushr 1
        }
    }
    return crc xor CRC_MASK
}

/**
 * 校验条目与字节内容是否相符：重算 CRC 并与条目记录值逐位比对。
 *
 * 条目校验值为负（`-1`，未校验标记）时无法构成有效比对，返回 false，禁把未校验条目
 * 当作完好条目放行；比对一致才返回 true。
 */
fun verify(entry: BackupEntry, bytes: ByteArray): Boolean {
    if (entry.crc32 < 0L) return false
    return entry.crc32 == crc32(bytes)
}
