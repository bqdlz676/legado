package io.legado.app.ui.map.astro

import io.legado.app.core.sky.CelestialCoordinateSolver
import io.legado.app.core.sky.PlanetEphemeris
import io.legado.app.ui.map.globe.astro.data.SiderealTime

/**
 * 天球自转 / 昼夜分界件（纯 JVM：时间与经纬度由调用方喂入，不读墙钟、不联网）。
 *
 * 〔自转口径〕地方恒星时 LST = GMST + 经度（东经为正），公式与系数同既有星空层
 * [SiderealTime]（IAU 1982/2000 近似，误差 <0.01°）；真实时刻推进 → LST 顺推 →
 * 天球视自转，不用固定循环动画。
 *
 * 〔昼夜口径〕太阳位置交 [CelestialCoordinateSolver] 出地平高度 / 方位；
 * 高度 >0 为昼，晨昏按 −6°…6° 平滑过渡出 [dayFactor]；解算失败落缺件标记，不猜昼夜。
 *
 * 〔时间 / 经度来源〕调用方喂入 UTC 毫秒戳（页面取系统墙钟）与观测点经纬度；
 * 无定位权限时经度回落默认长安示意 108.94°E，与既有投影源同口径，不在本件取定位。
 */
internal object SkyRotationClock {

    data class RotationReport(
        /** 地方恒星时（度，[0,360)）。 */
        val lstDeg: Double,
        /** 太阳赤经（度）；未解得为 NaN。 */
        val sunRaDeg: Double,
        /** 太阳赤纬（度）；未解得为 NaN。 */
        val sunDecDeg: Double,
        /** 太阳地平高度（度）；未解得落 null。 */
        val altitudeDeg: Double?,
        /** 太阳方位角（度）；未解得落 null。 */
        val azimuthDeg: Double?,
        /** 太阳是否地平以上。 */
        val aboveHorizon: Boolean,
        /** 昼因子 0（夜）…1（正午）；晨昏平滑过渡。 */
        val dayFactor: Float,
        /** 是否昼。 */
        val isDay: Boolean,
        /** 缺件原因；null = 解得。 */
        val missing: String?,
    )

    /** 由真实时刻 / 观测点推天球自转帧与昼夜分界；全程 runCatching 收口，缺件不穿透。 */
    fun rotate(nowMillis: Long, lat: Double, lon: Double, epochYear: Int): RotationReport {
        val lstDeg = SiderealTime.localSiderealTimeDeg(nowMillis, lon)
        var sunRa = Double.NaN
        var sunDec = Double.NaN
        var altitude: Double? = null
        var azimuth: Double? = null
        var above = false
        var missing: String? = null

        runCatching {
            val ephemeris = PlanetEphemeris.solve(listOf(PlanetEphemeris.BodyId.SUN), nowMillis)
            val solved = ephemeris as? PlanetEphemeris.EphemerisResult.Solved
            val sun = solved?.positions?.firstOrNull()
            if (sun == null) {
                missing = "太阳位置未解得"
            } else {
                sunRa = sun.raDeg
                sunDec = sun.decDeg
                val horizon = CelestialCoordinateSolver.solve(
                    target = CelestialCoordinateSolver.SkyTarget(sun.raDeg, sun.decDeg),
                    observer = CelestialCoordinateSolver.SkyObserver(
                        latDeg = lat,
                        lonDeg = lon,
                        observerYear = epochYear,
                    ),
                    utcMillis = nowMillis,
                )
                if (horizon is CelestialCoordinateSolver.CelestialResult.Solved) {
                    altitude = horizon.altitudeDeg
                    azimuth = horizon.azimuthDeg
                    above = horizon.visibility == CelestialCoordinateSolver.Visibility.ABOVE_HORIZON
                }
            }
        }.onFailure { missing = "天球自转解算异常：${it.message ?: "未知错误"}" }

        val alt = altitude
        val dayFactor = when {
            alt == null -> 0.5f
            alt >= 6.0 -> 1f
            alt <= -6.0 -> 0f
            else -> ((alt + 6.0) / 12.0).toFloat().coerceIn(0f, 1f)
        }
        return RotationReport(
            lstDeg = lstDeg,
            sunRaDeg = sunRa,
            sunDecDeg = sunDec,
            altitudeDeg = altitude,
            azimuthDeg = azimuth,
            aboveHorizon = above,
            dayFactor = dayFactor,
            isDay = above,
            missing = missing,
        )
    }
}
