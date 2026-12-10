package io.legado.app.core.a2.bloom2

import kotlin.math.ceil
import kotlin.math.ln

/**
 * 布隆参数推导内核：按预期条数 n 与目标误判率 p 推位图位宽 m 与哈希路数 k。
 *
 * 标准口径：m = ceil(-n · ln p / (ln 2)²)；k = ceil(m/n · ln 2)，且 k ≥ 1。
 * 为什么先推 m 再推 k：误判率随位宽下降、随哈希路数先降后升；给定目标 p 先定位宽，
 * 再取使假阳性最优点的路数，避免路数过多把位图过早填满。
 *
 * 纯算约束：不持全局可变状态，同 n / p 同规格；参数越界就地钳制并标 CLAMPED，不抛异常。
 */
object BloomConfig2 {

    private const val LN2 = 0.6931471805599453
    private const val MIN_FPP = 0.01
    private const val MAX_FPP = 0.99

    /** 由预期条数与目标误判率推位图位宽；expected / fpp 先经合法收口。 */
    fun requiredBits(expected: Int, fpp: Double): Int {
        val n = expected.coerceAtLeast(1)
        val p = clampFpp(fpp)
        val raw = -n * ln(p) / (LN2 * LN2)
        return ceil(raw).toInt().coerceAtLeast(1)
    }

    /** 由位宽与预期条数推哈希路数；位宽 ≤0 时回退 1 路。 */
    fun requiredHashCount(bits: Int, expected: Int): Int {
        val m = bits.coerceAtLeast(1)
        val n = expected.coerceAtLeast(1)
        val raw = m.toDouble() / n * LN2
        return ceil(raw).toInt().coerceAtLeast(1)
    }

    /**
     * 组合设计入口。
     * - expected ≤ 0：钳为 1，标 CLAMPED。
     * - fpp ≤ 0：钳为 0.01；fpp ≥ 1：钳为 0.99，标 CLAMPED。
     * - 参数合法：标 PLAIN。
     */
    fun design(expected: Int, fpp: Double): DesignedBloom2 {
        var mark = Mark2.PLAIN
        val n = if (expected <= 0) { mark = Mark2.CLAMPED; 1 } else expected
        val p = when {
            fpp <= 0.0 -> { mark = Mark2.CLAMPED; MIN_FPP }
            fpp >= 1.0 -> { mark = Mark2.CLAMPED; MAX_FPP }
            else -> fpp
        }
        val bits = requiredBits(n, p)
        val k = requiredHashCount(bits, n)
        return DesignedBloom2(BloomSpec2(bits = bits, hashCount = k, expected = n, targetFpp = p), mark)
    }

    /** 误判率夹回 (0,1) 内最近合法值。 */
    private fun clampFpp(fpp: Double): Double = when {
        fpp <= 0.0 -> MIN_FPP
        fpp >= 1.0 -> MAX_FPP
        else -> fpp
    }
}
