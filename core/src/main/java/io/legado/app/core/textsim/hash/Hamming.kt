package io.legado.app.core.textsim.hash

object Hamming {

    // 汉明距离：异或后置位即不同位；该度量对称，供查重做阈值比较
    fun distance(a: Long, b: Long): Int = Long.bitCount(a xor b)
}
