package io.legado.app.core.textsim.hash

object Hamming {

    // 汉明距离：异或后置位即不同位；该度量对称，供查重做阈值比较
    // 标准库符号为 countOneBits()（旧名 bitCount 已移除）；JVM 位运算与 java.lang.Long.bitCount 等价
    fun distance(a: Long, b: Long): Int = (a xor b).countOneBits()
}
