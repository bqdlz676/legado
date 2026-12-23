package io.legado.app.core.geo.place.distance

/**
 * 距离门面：先钳制两点坐标，再出球面距离；公里 / 里双单位换算统一在此完成。
 *
 * 为什么归 core：本件只做纯计算与单位换算，不读时钟、不读网络、不调地图 SDK；
 * 纯度闸：不 import android / androidx / java.io / java.time / coroutines / 日志 / 随机。
 *
 * 〔口径冻结〕
 * - 任一坐标含 NaN / ∞：落 [DistQuery.Invalid]，不进入球面公式。
 * - 越界经纬先经 [CoordClamp] 夹回区间，再喂给球面公式。
 * - 同点距离为 0（由 [SphereDistance.haversineKm] 短路保证）。
 * - 单位口径：1 公里 = 2 里（1 里 = 0.5 公里）；里值 = 公里值 × 2。
 */
object GeoDistance {

    /** 每公里折合里数：市制 1 里 = 500 米，故 1 公里 = 2 里。 */
    private const val LI_PER_KM: Double = 2.0

    /**
     * 公里距离主入口：钳制 → 球面距离 → 封闭结论。
     *
     * @return [DistQuery.Ok.km] 为公里值；输入非法时返回 [DistQuery.Invalid]。
     */
    fun distanceKm(a: SphereCoord, b: SphereCoord): DistQuery {
        val clampedA = CoordClamp.clamp(a.latDeg, a.lngDeg)
        val clampedB = CoordClamp.clamp(b.latDeg, b.lngDeg)
        if (clampedA.invalidReason != null) return DistQuery.Invalid("起点坐标非法：${clampedA.invalidReason}")
        if (clampedB.invalidReason != null) return DistQuery.Invalid("终点坐标非法：${clampedB.invalidReason}")

        return DistQuery.Ok(SphereDistance.haversineKm(clampedA.coord, clampedB.coord))
    }

    /**
     * 带单位的距离主入口：[unit] 为 KILOMETER 时出公里，为 LI 时出里。
     *
     * 换算放在门面而不是公式层：公式原生量纲是公里，单位展示口径由门面收口，
     * 避免各调用点各自乘除导致口径漂移。
     */
    fun distance(a: SphereCoord, b: SphereCoord, unit: DistanceUnit): DistQuery {
        when (val kmQuery = distanceKm(a, b)) {
            is DistQuery.Invalid -> return kmQuery
            is DistQuery.Ok -> {
                val value = when (unit) {
                    DistanceUnit.KILOMETER -> kmQuery.km
                    DistanceUnit.LI -> toLi(kmQuery.km)
                }
                return DistQuery.Ok(value)
            }
        }
    }

    /** 公里 → 里：公里值 × 2。 */
    fun toLi(km: Double): Double = km * LI_PER_KM

    /** 里 → 公里：里值 ÷ 2；与 [toLi] 互为逆换算。 */
    fun toKmFromLi(li: Double): Double = li / LI_PER_KM
}
