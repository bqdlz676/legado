package io.legado.app.core.random

/**
 * 确定性伪随机发生器（seed: Long → 固定序列，纯 JVM，禁 `kotlin.random.Random` / `java.util.Random`）。
 *
 * 为什么自写：视觉散布（角度 / 速率 / 磨损 / 虫蛀孔位）必须可复算——同一种子两次跑逐字段相等，
 * 单测与回放能钉帧；包一层 JDK / Kotlin 随机源会随库版本漂移，且可能读系统熵。本件用 64 位 LCG
 * （Numerical Recipes 常数）在源码内固定参数，同输入同序列，不读时钟、不读设备熵。
 *
 * 适用条件：仅用于视觉分布与抽签类编排，不承担密码学 / 抽样统计职责；`bound <= 0` 回退零值，不抛异常。
 */
class DeterministicRng(seed: Long) {

    /** LCG 乘子（Numerical Recipes）；状态推进常数。 */
    private val MULT: Long = 6364136223846793005L

    /** LCG 增量；状态推进常数。 */
    private val INC: Long = 1442695040888963407L

    /** 正长整型掩码：把状态压到非负区间，避免负余数污染取模结果。 */
    private val POSITIVE_MASK: Long = 0x7FFFFFFFFFFFFFFFL

    /** 双精度尾数位数；[0,1) 单位值由高位 52 位折算。 */
    private val DOUBLE_BITS: Int = 52

    /** 当前 LCG 状态；私有可变，外部无法篡改序列走向。 */
    private var state: Long = (seed xor SEED_SALT) and POSITIVE_MASK

    init {
        // 全零态在 LCG 中锁死恒为 0，置 1 兜底，保证序列可推进。
        if (state == 0L) state = 1L
    }

    /** 取下一个单位伪随机数，区间 [0, 1)：下界闭、上界开；取状态高位 52 位折算。 */
    fun nextDouble(): Double {
        advance()
        return (state ushr 11).toDouble() / (1L shl DOUBLE_BITS).toDouble()
    }

    /** 取下一个 [origin, bound) 区间双精度；bound <= origin 时回退 origin。 */
    fun nextDouble(origin: Double, bound: Double): Double =
        if (bound <= origin) origin else origin + nextDouble() * (bound - origin)

    /** 取 `0..bound-1` 区间随机整数；`bound <= 0` 返回 0。 */
    fun nextInt(bound: Int): Int {
        if (bound <= 0) return 0
        advance()
        return (state % bound.toLong()).toInt()
    }

    /** 取 `0..bound-1` 区间随机长整型；`bound <= 0` 返回 0。 */
    fun nextLong(bound: Long): Long {
        if (bound <= 0L) return 0L
        advance()
        return state % bound
    }

    /** 取任意非负长整型随机值。 */
    fun nextLong(): Long {
        advance()
        return state
    }

    /** 推进一格 LCG 状态；只做整型乘法与加常数，无平台随机源。 */
    private fun advance() {
        state = (state * MULT + INC) and POSITIVE_MASK
    }

    private companion object {
        /** 种子异或盐：打散相近种子（如 0 / 1）的初始状态，避免首值过近。 */
        // 0x9E3779B97F4A7C15 的有符号写法：Kotlin 十进制/十六进制字面量超 Long.MAX 会报 Value out of range。
        const val SEED_SALT: Long = -7046029254386353131L
    }
}
