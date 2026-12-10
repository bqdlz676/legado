package io.legado.app.core.a2.sky2

/** 赤道坐标：raDeg 赤经（度，0–360），decDeg 赤纬（度，−90–90）。 */
data class Equatorial(val raDeg: Double, val decDeg: Double)

/** 黄道坐标：lonDeg 黄经（度，0–360），latDeg 黄纬（度，−90–90）。 */
data class Ecliptic(val lonDeg: Double, val latDeg: Double)

/** 地平坐标：altDeg 高度角（度，地平以上为正），azDeg 方位角（度，北起顺时针 0–360）。 */
data class Horizon(val altDeg: Double, val azDeg: Double)

/**
 * 坐标换算回执。
 *
 * @param equatorial 换算得到的赤道坐标；不涉及该口径时为 null
 * @param ecliptic 换算得到的黄道坐标；不涉及该口径时为 null
 * @param horizon 换算得到的地平坐标；不涉及该口径时为 null
 * @param wrapped 赤经 / 黄经 / 方位角圆周越界，已归一到 [0,360)
 * @param assumed 极区或残缺输入兜底落定，待上层复核
 * @param invalid 输入非有限量，坐标不可换算
 */
data class CoordResult(
    val equatorial: Equatorial?,
    val ecliptic: Ecliptic?,
    val horizon: Horizon?,
    val wrapped: Boolean,
    val assumed: Boolean,
    val invalid: Boolean,
)

/**
 * 天球坐标互转：赤道 ↔ 黄道、赤道 → 地平。
 *
 * 为什么用 J2000 平黄经交角而不是岁差展开：本件是列表 / 图示的对照口径，只保证同一历元内
 * 两套坐标可互算，不做岁差章动修正；交角取现代平黄赤交角，长期精度留给星历层复核。
 */
object SkyCoords {

    /** J2000.0 平黄赤交角（度）。 */
    const val OBLIQUITY_DEG: Double = 23.439

    private const val DEG: Double = Math.PI / 180.0

    private fun badNumber(vararg values: Double): Boolean =
        values.any { it.isNaN() || it.isInfinite() }

    private fun wrap360(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    private fun clampDec(deg: Double): Double = deg.coerceIn(-90.0, 90.0)

    /** 赤道坐标 → 黄道坐标；赤经按圆周归一，赤纬夹到 [−90,90]。 */
    fun equatorialToEcliptic(eq: Equatorial): CoordResult {
        if (badNumber(eq.raDeg, eq.decDeg)) {
            return CoordResult(null, null, null, wrapped = false, assumed = false, invalid = true)
        }
        val wrapped = eq.raDeg < 0.0 || eq.raDeg >= 360.0
        val alpha = wrap360(eq.raDeg) * DEG
        val delta = clampDec(eq.decDeg) * DEG
        val eps = OBLIQUITY_DEG * DEG

        val sinBeta = Math.sin(delta) * Math.cos(eps) - Math.cos(delta) * Math.sin(eps) * Math.sin(alpha)
        val sinLambda = Math.cos(delta) * Math.sin(alpha) * Math.cos(eps) + Math.sin(delta) * Math.sin(eps)
        val cosLambda = Math.cos(delta) * Math.cos(alpha)
        val beta = Math.asin(sinBeta.coerceIn(-1.0, 1.0))
        val lambda = Math.atan2(sinLambda, cosLambda) / DEG

        return CoordResult(
            equatorial = eq,
            ecliptic = Ecliptic(wrap360(lambda), beta / DEG),
            horizon = null,
            wrapped = wrapped,
            assumed = false,
            invalid = false,
        )
    }

    /** 黄道坐标 → 赤道坐标；与 [equatorialToEcliptic] 同一交角口径，往返可复现。 */
    fun eclipticToEquatorial(ec: Ecliptic): CoordResult {
        if (badNumber(ec.lonDeg, ec.latDeg)) {
            return CoordResult(null, null, null, wrapped = false, assumed = false, invalid = true)
        }
        val wrapped = ec.lonDeg < 0.0 || ec.lonDeg >= 360.0
        val lambda = wrap360(ec.lonDeg) * DEG
        val beta = clampDec(ec.latDeg) * DEG
        val eps = OBLIQUITY_DEG * DEG

        val sinDelta = Math.sin(beta) * Math.cos(eps) + Math.cos(beta) * Math.sin(eps) * Math.sin(lambda)
        val sinAlpha = Math.cos(beta) * Math.sin(lambda) * Math.cos(eps) - Math.sin(beta) * Math.sin(eps)
        val cosAlpha = Math.cos(beta) * Math.cos(lambda)
        val delta = Math.asin(sinDelta.coerceIn(-1.0, 1.0))
        val alpha = Math.atan2(sinAlpha, cosAlpha) / DEG

        return CoordResult(
            equatorial = Equatorial(wrap360(alpha), delta / DEG),
            ecliptic = ec,
            horizon = null,
            wrapped = wrapped,
            assumed = false,
            invalid = false,
        )
    }

    /**
     * 赤道坐标 → 地平坐标。
     *
     * @param eq 赤道坐标
     * @param latitudeDeg 观测点地理纬度（度，北正南负）
     * @param hourAngleDeg 时角（度，子午圈西向为正；0 即上中天）
     */
    fun equatorialToHorizon(eq: Equatorial, latitudeDeg: Double, hourAngleDeg: Double): CoordResult {
        if (badNumber(eq.raDeg, eq.decDeg, latitudeDeg, hourAngleDeg)) {
            return CoordResult(null, null, null, wrapped = false, assumed = false, invalid = true)
        }
        val phi = clampDec(latitudeDeg) * DEG
        val delta = clampDec(eq.decDeg) * DEG
        val hAngle = hourAngleDeg * DEG

        val sinAlt = Math.sin(phi) * Math.sin(delta) + Math.cos(phi) * Math.cos(delta) * Math.cos(hAngle)
        val alt = Math.asin(sinAlt.coerceIn(-1.0, 1.0))
        val cosAlt = Math.cos(alt)

        val sinAz = -Math.cos(delta) * Math.sin(hAngle) / cosAlt.coerceIn(1e-12, 1.0)
        val cosAz = (Math.sin(delta) - Math.sin(phi) * sinAlt) / (Math.cos(phi) * cosAlt).coerceIn(1e-12, 1.0)
        val az = Math.atan2(sinAz, cosAz) / DEG

        return CoordResult(
            equatorial = eq,
            ecliptic = null,
            horizon = Horizon(alt / DEG, wrap360(az)),
            wrapped = false,
            assumed = cosAlt < 1e-9,
            invalid = false,
        )
    }
}
