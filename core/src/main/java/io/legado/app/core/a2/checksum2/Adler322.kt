package io.legado.app.core.a2.checksum2

/**
 * Adler-32 内核（纯算：只吃 ByteArray，无 IO / 流 / 线程 / 可变全局）。
 *
 * 口径：a 初值 1、b 初值 0，每字节 a=(a+byte) mod 65521，b=(b+a) mod 65521，
 * 回执 (b<<16)|a；与 zlib Adler-32 同口径，但本层自行迭代，不调现成实现。
 */
object Adler322 {

    /** Adler 素数模数 65521。 */
    private const val MOD = 65521

    /** 计算 Adler-32；空输入回执基线 1（a=1,b=0）并标 ASSUMED。 */
    fun compute(bytes: ByteArray): AdlerRead2 {
        if (bytes.isEmpty()) return AdlerRead2(1L, ChecksumMark2.ASSUMED)
        var a = 1
        var b = 0
        for (x in bytes) {
            a = (a + (x.toInt() and 0xFF)) % MOD
            b = (b + a) % MOD
        }
        val value = ((b.toLong() shl 16) or a.toLong()) and 0xFFFFFFFFL
        return AdlerRead2(value, ChecksumMark2.PLAIN)
    }
}
