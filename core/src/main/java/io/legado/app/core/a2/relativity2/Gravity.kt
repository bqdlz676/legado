package io.legado.app.core.a2.relativity2

/** 万有引力常数（m³·kg⁻¹·s⁻²），弱场近似用。 */
const val GRAVITATIONAL_CONSTANT: Double = 6.67430e-11

/**
 * 引力红移回执（弱场近似）。
 *
 * @param z 红移量 Δν/ν ≈ GM/(r c²)；引力越强 z 越大
 * @param timeFactor 引力钟慢因子 sqrt(1 − 2GM/(r c²))；1 为无引力场
 * @param invalid 质量 / 半径非正，或场强强到因子开方无实值（黑洞视界内）
 */
data class RedshiftResult(
    val z: Double,
    val timeFactor: Double,
    val invalid: Boolean,
)

/**
 * 引力红移与引力时间膨胀（弱场牛顿近似）。
 *
 * 为什么用弱场一阶式而不是史瓦西度规展开：本件是量级对照口径，只给“地面钟比高空钟慢多少”
 * 的粗近似；致密天体近场需星历 / 广义相对论层回填，本件不强行给开方负数。
 */
object GravitationalRedshift {

    /**
     * 由中心质量 [massKg] 与距质心半径 [radiusM] 求红移。
     * 质量或半径非正判 invalid；2GM/(rc²) ≥ 1 时因子无实值，判 invalid。
     */
    fun shift(massKg: Double, radiusM: Double): RedshiftResult {
        if (massKg.isNaN() || massKg.isInfinite() || radiusM.isNaN() || radiusM.isInfinite()) {
            return RedshiftResult(Double.NaN, Double.NaN, invalid = true)
        }
        if (massKg <= 0.0 || radiusM <= 0.0) {
            return RedshiftResult(Double.NaN, Double.NaN, invalid = true)
        }
        val mu = 2.0 * GRAVITATIONAL_CONSTANT * massKg / (radiusM * SPEED_OF_LIGHT * SPEED_OF_LIGHT)
        if (mu >= 1.0) {
            return RedshiftResult(Double.NaN, Double.NaN, invalid = true)
        }
        val z = mu / 2.0
        val factor = Math.sqrt(1.0 - mu)
        return RedshiftResult(z = z, timeFactor = factor, invalid = false)
    }
}

/**
 * 双生子往返回执。
 *
 * @param earthElapsed 地面参考系经历的总时长
 * @param outboundProper 出航段飞船固有时
 * @param inboundProper 归航段飞船固有时
 * @param totalProper 飞船全程固有时
 * @param ageGap 地面比飞船多出的年龄差（地面时钟 − 飞船时钟）
 * @param invalid 任一段速度不可信，往返累积不可算
 */
data class TwinTripResult(
    val earthElapsed: Double,
    val outboundProper: Double,
    val inboundProper: Double,
    val totalProper: Double,
    val ageGap: Double,
    val invalid: Boolean,
)

/**
 * 双生子佯谬往返累积：出航 / 归航各半程，分别按各自速度求固有时再相加。
 *
 * 为什么分段而不是套一个平均速度：两段方向相反、速度可不同，固有时必须按段收缩；
 * 地面时长对半切分是对照口径，真实航线的段长分配由上层传入。
 */
object TwinParadox {

    /**
     * 地面经历 [earthElapsed]，出航速度 [outboundSpeed]、归航速度 [inboundSpeed]（m/s）。
     * 任一段速度 ≥c 或非有限量，整趟判 invalid；地面时长为负截到 0。
     */
    fun travel(
        earthElapsed: Double,
        outboundSpeed: Double,
        inboundSpeed: Double,
    ): TwinTripResult {
        if (earthElapsed.isNaN() || earthElapsed.isInfinite()) {
            return TwinTripResult(Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, invalid = true)
        }
        val outbound = TimeDilation.dilate(earthElapsed / 2.0, outboundSpeed)
        val inbound = TimeDilation.dilate(earthElapsed / 2.0, inboundSpeed)
        if (outbound.invalid || inbound.invalid) {
            return TwinTripResult(
                earthElapsed = earthElapsed,
                outboundProper = Double.NaN,
                inboundProper = Double.NaN,
                totalProper = Double.NaN,
                ageGap = Double.NaN,
                invalid = true,
            )
        }
        val totalProper = outbound.properTime + inbound.properTime
        return TwinTripResult(
            earthElapsed = earthElapsed,
            outboundProper = outbound.properTime,
            inboundProper = inbound.properTime,
            totalProper = totalProper,
            ageGap = earthElapsed - totalProper,
            invalid = false,
        )
    }
}
