package io.legado.app.core.textsim.hash

import io.legado.app.core.textsim.gram.Shingle

object SimHash {

    // 空输入返回 0L：无任何投票时指纹有确定空态，便于上层判空与距离计算，避免隐式随机指纹
    fun of(shingles: List<Shingle>): Long {
        if (shingles.isEmpty()) return 0L
        val votes = IntArray(64) // 64 位逐位投票：置位记 +1，未置位记 -1，最终正数位置 1
        for (shingle in shingles) {
            val word = mix(shingle.hash)
            for (bit in 0 until 64) {
                val mask = 1L shl bit
                votes[bit] += if ((word and mask) != 0L) 1 else -1
            }
        }
        var fingerprint = 0L
        for (bit in 0 until 64) {
            if (votes[bit] > 0) fingerprint = fingerprint or (1L shl bit)
        }
        return fingerprint
    }

    // 固定常量打散：把 32 位 shingle 哈希扩成 64 位稳定签名；纯整数运算，不引随机数
    private fun mix(hash: Int): Long {
        var x = hash.toLong() and 0xFFFFFFFFL
        x = x xor (x ushr 33)
        // 补码负数写法：Kotlin 拒绝高位置 1 的无符号 Long 十六进制字面量；负数与原位模式低 64 位乘法完全等价
        x = x * -0x00AE502812AA7333L // 原无符号位模式 0xFF51AFD7ED558CCD
        x = x xor (x ushr 33)
        x = x * -0x3B314601E57A13ADL // 原无符号位模式 0xC4CEB9FE1A85EC53
        x = x xor (x ushr 33)
        return x
    }
}
