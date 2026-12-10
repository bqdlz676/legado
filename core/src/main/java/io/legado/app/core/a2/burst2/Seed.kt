package io.legado.app.core.a2.burst2

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** 单颗粒子初始极坐标落点。 */
data class SeedParticle(val radius: Double, val angle: Double)

/**
 * 撒点结果。
 *
 * @param particles 初始落点；invalid 时为空列表
 * @param requestedCount 入参粒子数，供非法支路对账留痕
 * @param peakRadius 入参最外半径；invalid 时原样回传
 * @param invalid 粒子数 ≤0 或半径 ≤0（含非有限值），未产出粒子
 * @param clamped 角度抖动超出 ±半格，已钳到边界内
 */
data class SeedResult(
    val particles: List<SeedParticle>,
    val requestedCount: Int,
    val peakRadius: Double,
    val invalid: Boolean,
    val clamped: Boolean,
)

/**
 * 墨爆粒子初始分布：极坐标撒点，半径幂律衰减，角度等分加抖动。
 *
 * 为什么抖动方向用黄金角正弦派生而不是接随机数：内核必须纯 JVM 可复现，
 * 测试要能对落点区间做确定性断言；随机源属于上层接线职责，不在本层引入。
 */
object Seed {

    /** 幂律衰减指数：半径随归一化序号向内收拢，指数越大外层越空。 */
    private const val POWER = 1.5

    /**
     * 按 count 等分圆周撒点。
     *
     * @param count 期望粒子数
     * @param peakRadius 最外粒子半径
     * @param jitter 角度抖动量（弧度），超出 ±半格时钳制并标 clamped
     */
    fun scatter(count: Int, peakRadius: Double, jitter: Double): SeedResult {
        val invalid = count <= 0 || peakRadius <= 0.0 || !peakRadius.isFinite()
        if (invalid) {
            return SeedResult(emptyList(), count, peakRadius, invalid = true, clamped = false)
        }

        val halfSlot = PI / count
        val clamped = !jitter.isFinite() || jitter < -halfSlot || jitter > halfSlot
        val jitterIn = if (!jitter.isFinite()) 0.0 else jitter.coerceIn(-halfSlot, halfSlot)

        val particles = List(count) { i ->
            val baseAngle = 2.0 * PI * i / count
            val direction = if (sin(i * 2.399963229728653) >= 0.0) 1.0 else -1.0
            val angle = baseAngle + jitterIn * direction
            val u = (count - i).toDouble() / count
            val radius = peakRadius * u.pow(POWER)
            SeedParticle(radius = radius, angle = angle)
        }
        return SeedResult(particles, count, peakRadius, invalid = false, clamped = clamped)
    }
}
