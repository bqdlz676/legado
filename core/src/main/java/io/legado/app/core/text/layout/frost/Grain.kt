package io.legado.app.core.text.layout.frost

/**
 * 确定性颗粒噪点：按像素坐标 + 种子出 [-1,1] 伪随机标量。同坐标同种子必等，
 * 滚动 / 重绘不换种子就不会颗粒乱跳；本件只出标量，不写缓冲、不接绘制。
 *
 * 〔确定性口径〕哈希全程整型位运算，不碰时间戳 / 随机源；强度只做线性缩放，
 * 不改坐标到噪点的映射。强度 ≤0（含非有限）返 0 不抛；>1 钳回 1，口径同 [FrostSpec]。
 */
object Grain {

    // 下列 64 位雪崩常数按有符号 Long 补码书写；整型位模式不变，只要求序列确定。

    /** x 坐标混入乘数：Fibonacci 风格黄金分割长整数，打散低位相邻坐标。 */
    private const val MUL_X: Long = -7046029254386353131L

    /** y 坐标混入乘数：与 MUL_X 错开，避免 x/y 互换后哈希重合。 */
    private const val MUL_Y: Long = -4417276706812531889L

    /** splitmix64 终混常数一。 */
    private const val MIX_C1: Long = -4658895280553007687L

    /** splitmix64 终混常数二。 */
    private const val MIX_C2: Long = -7723592293110705685L

    /**
     * 取 (x, y, seed) 处噪点：原始标量 ∈ [-1,1]，乘强度后落 [-strength, strength]。
     * 强度 ≤0 直接返 0，不进哈希；非有限强度按 0 处理。
     */
    fun grainAt(x: Int, y: Int, seed: Long, strength: Double): Double {
        if (strength <= 0.0 || !strength.isFinite()) return 0.0
        val effective = strength.coerceAtMost(1.0)
        return rawNoise(x, y, seed) * effective
    }

    /** 坐标 + 种子整型终混，取高 32 位无符号值映射到 [-1,1]。 */
    private fun rawNoise(x: Int, y: Int, seed: Long): Double {
        var h = seed xor (x.toLong() * MUL_X) xor (y.toLong() * MUL_Y)
        h = h xor (h ushr 30)
        h *= MIX_C1
        h = h xor (h ushr 27)
        h *= MIX_C2
        h = h xor (h ushr 31)
        val unsignedHigh = (h ushr 32) and 0xFFFFFFFFL
        val unit = unsignedHigh.toDouble() / 0xFFFFFFFFL.toDouble()
        return unit * 2.0 - 1.0
    }
}
