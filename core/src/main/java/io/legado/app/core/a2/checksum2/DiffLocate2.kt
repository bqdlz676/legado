package io.legado.app.core.a2.checksum2

/**
 * 差异位置定位内核（纯算：只吃 ByteArray，无 IO / 流 / 线程 / 可变全局）。
 *
 * 口径：等长时逐字节比对，回执首个及后续相异下标列表；
 * 长度不一致不可按位比对，回执空表并标 INVALID；双空输入标 ASSUMED。
 */
object DiffLocate2 {

    /** 定位 [a] 与 [b] 的相异下标。 */
    fun locate(a: ByteArray, b: ByteArray): DiffReport2 {
        if (a.isEmpty() && b.isEmpty()) return DiffReport2(emptyList(), ChecksumMark2.ASSUMED)
        if (a.size != b.size) return DiffReport2(emptyList(), ChecksumMark2.INVALID)
        val differing = ArrayList<Int>()
        for (i in a.indices) {
            if (a[i] != b[i]) differing.add(i)
        }
        return DiffReport2(differing, ChecksumMark2.PLAIN)
    }
}
