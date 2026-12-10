package io.legado.app.core.textsim.hash

object Hamming {

    // 汉明距离：异或后置位即不同位；该度量对称，供查重做阈值比较
    // 为什么不用 java.lang.Long.bitCount：Kotlin 把 java.lang.Long 映射成 kotlin.Long，
    // 写成 Java 静态调用会报 Unresolved reference 'bitCount'（CI 实测 e: Hamming.kt:6:48）。
    // 改用 Kotlin 标准库 countOneBits（1.5+，纯 JVM 位运算，等价于 Java 的 Long.bitCount）。
    fun distance(a: Long, b: Long): Int = (a xor b).countOneBits()
}
