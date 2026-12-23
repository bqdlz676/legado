package io.legado.app.core.inkburst.emit

/**
 * 自写线性同余发生器（LCG）：墨爆初速分布的确定性伪随机序列。
 *
 * 〔为什么自写而不用 kotlin.random.Random〕
 * 1. 复现性：LCG 参数（乘子 / 增量 / 模）固定在源码内，整型运算在任何 JVM 版本上逐位一致；
 *    Random 的种子混合与实现细节可能随库版本调整，跨环境重放会漂移。
 * 2. 单测稳定：同种子两次取流，序列逐值相等，断言可写死容差端点，不受平台熵影响。
 * 3. 无系统随机源：不读时钟、不读设备熵，满足纯 JVM 确定性约束。
 *
 * 〔适用条件〕仅用于视觉分布（角度 / 速率分化），不用于密码学；LCG 低位周期性弱，
 * 视觉分化对低位周期不敏感，本件不承担任何加密或抽样统计职责。
 */
class LcgSequence(seed: Int) {

    // glibc rand 经典 LCG 参数：乘子 1103515245、增量 12345、模 2^31。
    private var state: Long = (seed.toLong() xor SEED_SALT) and MASK

    init {
        // 全零态在 LCG 中锁死恒为 0，置 1 兜底，保证序列可推进。
        if (state == 0L) state = 1L
    }

    /** 取下一个单位伪随机数，区间 [0, 1)：下界闭、上界开。 */
    fun nextUnit(): Double {
        state = (state * MULT + INC) and MASK
        return state.toDouble() / MODULUS.toDouble()
    }

    /** 取对称偏移：把 [0,1) 映射到 [-half, half)，供锥角 / 速率扰动使用。 */
    fun nextSigned(half: Double): Double = (nextUnit() - 0.5) * 2.0 * half

    private companion object {
        const val MULT: Long = 1103515245L
        const val INC: Long = 12345L
        const val MODULUS: Long = 1L shl 31
        const val MASK: Long = MODULUS - 1L
        const val SEED_SALT: Long = 0x9E3779B9L
    }
}
