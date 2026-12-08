package io.legado.app.core.textsim.hash

object Hamming {

    // 汉明距离：异或后置位即不同位；该度量对称，供查重做阈值比较
    // Kotlin 的 kotlin.Long 无 bitCount 成员，调 JDK Long 静态位计数；异或再计数口径不变
    fun distance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
}
