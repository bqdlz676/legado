package io.legado.app.core.a2.hash2

/**
 * FNV-1a 稳定散列内核。
 *
 * 纯算约束：只吃字符编码值，不读文件、不联网、不持可变全局；同输入同输出，跨 JVM 版本可回归对账。
 * 为什么自实现 FNV 而不引外部散列库：FNV 偏移基值与素数是标准常量，逐字符「异或再乘素数」
 * 的口径确定，测试可钉固定期望值；外部库版本升级可能换种子换口径，破坏可复现性。
 */
object Fnv1a2 {

    private const val FNV32_BASIS = 2166136261L
    private const val FNV32_PRIME = 16777619L
    /** 14695981039346656037 的有符号 Long 位模式（Python two's complement 回算一致）。 */
    private const val FNV64_BASIS = -3750763034362895579L
    private const val FNV64_PRIME = 1099511628211L
    private const val MASK32 = 0xFFFFFFFFL

    /**
     * FNV-1a 32 位散列。
     * @return 无符号 32 位值（0 .. 2^32-1）；空串返回偏移基线本身。
     */
    fun hash32(text: String): Long {
        var h = FNV32_BASIS
        for (ch in text) {
            h = (h xor ch.code.toLong()) and MASK32
            h = (h * FNV32_PRIME) and MASK32
        }
        return h
    }

    /**
     * FNV-1a 64 位散列。
     * @return 有符号 Long 位模式；空串返回基线的有符号位模式。
     */
    fun hash64(text: String): Long {
        var h = FNV64_BASIS
        for (ch in text) {
            h = h xor ch.code.toLong()
            h *= FNV64_PRIME
        }
        return h
    }
}
