package io.legado.app.ui.map.build

/**
 * 种子驱动的确定性 PRNG（SplitMix64），纯 Kotlin Long 算术，不依赖 java.util.Random。
 *
 * 为什么自实现：场景生成要求「同种子两次生成同结果」可断言；平台随机数的实现与种子口径
 * 可能随版本漂移，纯算术序列才能跨机器、跨运行保持一致。
 *
 * 线程口径：非线程安全。同一条管线内每个区块持独立实例，互不共享可变状态。
 */
class DeterministicRng(seed: Long) {

    private var state: Long = seed

    /** 取下一个 64 位随机整数，覆盖完整 Long 区间。 */
    fun nextLong(): Long {
        state += GOLDEN_GAMMA
        var z = state
        z = (z xor (z ushr 30)) * MIX_MULT_A
        z = (z xor (z ushr 27)) * MIX_MULT_B
        z = z xor (z ushr 31)
        return z
    }

    /** 取 [0, bound) 区间整数；bound 必须为正，否则抛 IllegalArgumentException（边界安全，不返回越界值）。 */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "nextInt bound 必须为正，实际=$bound" }
        val mask = maskFor(bound)
        while (true) {
            val value = (nextLong() and mask).toInt()
            if (value < bound) return value
        }
    }

    /** 取 [0, 1) 单精度浮点。 */
    fun nextFloat(): Float = (nextLong() ushr 40) / (1L shl 24).toFloat()

    /** 取 [0, 1) 双精度浮点。 */
    fun nextDouble(): Double = (nextLong() ushr 11) / (1L shl 53).toDouble()

    /** 生成不小于 bound-1 的最小二进制掩码；拒绝采样落在掩码内再拒收越界值。 */
    private fun maskFor(bound: Int): Long {
        var mask = (bound - 1).toLong()
        mask = mask or (mask ushr 1)
        mask = mask or (mask ushr 2)
        mask = mask or (mask ushr 4)
        mask = mask or (mask ushr 8)
        mask = mask or (mask ushr 16)
        mask = mask or (mask ushr 32)
        return mask
    }

    companion object {
        private const val GOLDEN_GAMMA: Long = 0x9E3779B97F4A7C15L
        private const val MIX_MULT_A: Long = 0xBF58476D1CE4E5B9L
        private const val MIX_MULT_B: Long = 0x94D049BB133111EBL

        /** 由主种子与区块坐标派生独立子种子，保证相邻区块序列互不串扰。 */
        fun derive(seed: Long, coord: ChunkCoord): Long {
            return seed xor
                (coord.x.toLong() * GOLDEN_GAMMA) xor
                (coord.z.toLong() * MIX_MULT_A)
        }
    }
}
