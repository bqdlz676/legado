package io.legado.app.core.sky.catalog

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * 黄道岁差简化换算（纯 JVM、确定性、零平台依赖；不引日期库、不取时钟）。
 *
 * ## 公式（IAU 2000 简化口径，黄道坐标系过渡）
 *
 * 1. 赤道坐标 (α, δ) → 黄道坐标 (λ, β)，黄赤交角取 J2000 定值 ε = 23.4392911°：
 *    - sin β = sin δ·cos ε + cos δ·sin ε·sin α
 *    - λ = atan2( sin α·cos ε − tan δ·sin ε, cos α )
 * 2. 黄道经度加岁差：Δλ = p·T，p = 5028.796195″/儒略世纪（黄道岁差常数，IAU 2000），
 *    T = (toYearEpoch − fromYearEpoch) / 100；黄道纬度 β' = β（简化式忽略极移与交角变化）。
 * 3. 黄道坐标 (λ', β') → 赤道坐标 (α', δ')：
 *    - sin δ' = sin β'·cos ε − cos β'·sin ε·sin λ'
 *    - α' = atan2( sin λ'·cos ε + tan β'·sin ε, cos λ' )
 *
 * ## 适用年份区间
 *
 * - 本件为低精度简化式：忽略章动、自行、光行差、黄道极移动与黄赤交角长期变化。
 * - 适用 [YEAR_RANGE_LO, YEAR_RANGE_HI]（1800–2200，J2000 前后各 200 年）；区间外仍出数值，
 *   误差随世纪数放大，仅作定性演示，不做历表级精度断言。
 * - 历元口径：公历年（小数年可入参，如 2000.0）；J2000.0 对应 2000.0。
 */
object Precession {

    /** J2000.0 历元公历年。 */
    const val EPOCH_J2000: Double = 2000.0

    /** 黄赤交角 ε（度，J2000 定值；简化式不做长期交角修正）。 */
    const val OBLIQUITY_J2000_DEG: Double = 23.4392911

    /** 黄道岁差常数 p（角秒 / 儒略世纪，IAU 2000 简化值）。 */
    const val PRECESSION_ARCSEC_PER_CENTURY: Double = 5028.796195

    /** 一个儒略世纪的年数。 */
    private const val YEARS_PER_CENTURY: Double = 100.0

    /** 角秒折度常数：3600 角秒 = 1°。 */
    private const val ARCSEC_PER_DEG: Double = 3600.0

    /** 适用年份区间下界（含）；区间外降级为定性演示。 */
    const val YEAR_RANGE_LO: Double = 1800.0

    /** 适用年份区间上界（含）；区间外降级为定性演示。 */
    const val YEAR_RANGE_HI: Double = 2200.0

    /** 年份是否落在简化式适用区间内；供上层留痕，本件不拒入区间外年份。 */
    fun inRange(yearEpoch: Double): Boolean =
        yearEpoch.isFinite() && yearEpoch in YEAR_RANGE_LO..YEAR_RANGE_HI

    /**
     * 赤道坐标岁差换算：fromYearEpoch → toYearEpoch。
     *
     * @param raDeg 赤经（度，J2000 历元口径输入）
     * @param decDeg 赤纬（度）
     * @return 目标历元的 (赤经度 [0,360), 赤纬度 [-90,90])；非有限入参原样返回。
     */
    fun precess(
        raDeg: Double,
        decDeg: Double,
        fromYearEpoch: Double,
        toYearEpoch: Double,
    ): Pair<Double, Double> {
        if (!raDeg.isFinite() || !decDeg.isFinite() ||
            !fromYearEpoch.isFinite() || !toYearEpoch.isFinite()
        ) {
            return raDeg to decDeg
        }
        val eps = Math.toRadians(OBLIQUITY_J2000_DEG)
        val alpha = Math.toRadians(normalizeRa(raDeg))
        val delta = Math.toRadians(decDeg.coerceIn(-90.0, 90.0))

        // ① 赤道 → 黄道。
        val sinBeta = sin(delta) * cos(eps) + cos(delta) * sin(eps) * sin(alpha)
        val beta = Math.asin(sinBeta.coerceIn(-1.0, 1.0))
        val lambda = atan2(
            sin(alpha) * cos(eps) - tan(delta) * sin(eps),
            cos(alpha),
        )

        // ② 黄道经度加岁差；纬度不变（简化口径）。
        val centuries = (toYearEpoch - fromYearEpoch) / YEARS_PER_CENTURY
        val deltaLambda = Math.toRadians(
            PRECESSION_ARCSEC_PER_CENTURY * centuries / ARCSEC_PER_DEG,
        )
        val lambdaPrime = lambda + deltaLambda

        // ③ 黄道 → 赤道。
        val sinDeltaPrime = sin(beta) * cos(eps) - cos(beta) * sin(eps) * sin(lambdaPrime)
        val decPrime = Math.asin(sinDeltaPrime.coerceIn(-1.0, 1.0))
        val raPrime = atan2(
            sin(lambdaPrime) * cos(eps) + tan(beta) * sin(eps),
            cos(lambdaPrime),
        )
        return normalizeRa(Math.toDegrees(raPrime)) to Math.toDegrees(decPrime)
    }

    /**
     * 两点赤道坐标间的球面角距（度）；供单测断言岁差位移量级，不进生产链路。
     */
    fun displacementDeg(
        ra1: Double,
        dec1: Double,
        ra2: Double,
        dec2: Double,
    ): Double {
        val phi1 = Math.toRadians(dec1)
        val phi2 = Math.toRadians(dec2)
        val dRa = Math.toRadians(normalizeRa(ra2) - normalizeRa(ra1))
        val cosD = (sin(phi1) * sin(phi2) + cos(phi1) * cos(phi2) * cos(dRa)).coerceIn(-1.0, 1.0)
        return Math.toDegrees(kotlin.math.acos(cosD))
    }

    /** 赤经折回 [0,360)；非有限值原样返回。 */
    private fun normalizeRa(raDeg: Double): Double {
        if (!raDeg.isFinite()) return raDeg
        val wrapped = raDeg % 360.0
        return if (wrapped < 0.0) wrapped + 360.0 else wrapped
    }
}
