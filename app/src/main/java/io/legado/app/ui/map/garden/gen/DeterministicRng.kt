package io.legado.app.ui.map.garden.gen

/**
 * 确定性伪随机数发生器（xorshift64）。
 *
 * 为什么自实现：生成层要求「同种子两次生成逐字段相等」，随机序列必须只由种子决定；
 * 不依赖 java.util.Random 的内部实现，避免不同运行时之间序列漂移。
 * 纯 JVM，无 Android 依赖；实例内部可变，仅在单条生成流水线内使用，不跨线程共享。
 */
internal class DeterministicRng(seed: Long) {

    private var state: Long = if (seed == 0L) DEFAULT_STATE else seed

    /** 取下一个 64 位随机数；xorshift64 三步异或移位。 */
    fun nextLong(): Long {
        var x = state
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        state = x
        return x
    }

    /** 取 [0, bound) 内的非负随机整数；bound 必须为正。 */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "随机上界必须为正: $bound" }
        // 掩码抹掉符号位后取模，结果恒非负；mod 在 Long 上返回 Long，这里显式收窄到 Int。
        return ((nextLong() and Long.MAX_VALUE) % bound).toInt()
    }

    private companion object {
        /** 种子为 0 时的兜底初值：0 会让 xorshift 卡死在 0，必须替换为非零常量。 */
        const val DEFAULT_STATE = -5527491749637104369L
    }
}
