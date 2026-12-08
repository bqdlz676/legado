package io.legado.app.core.topic.satellite

import io.legado.app.core.globe.GlobeProjection
import io.legado.app.core.observer.Observer
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 卫星轨道六根数内核 · ECI 位置 + 观测者地平换算（纯 JVM，零平台依赖）。
 *
 * ## 定位（D-14 相对论卫星专题 · 轨道几何段）
 *
 * 承接 `satellites.json` 的轨道六根数（半长轴 a / 偏心率 e / 倾角 i / 升交点赤经 Ω /
 * 近地点幅角 ω / 历元平近点角 M0 + 历元时刻），按二体开普勒模型推任意时刻的 ECI
 * 惯性系位置，再转到地固系（ECEF）与观测者局部 ENU 站心基架，出方位角 / 高度角 /
 * 斜距。本件只做轨道与几何换算：不读系统时钟、不联网、不接 TLE 刷新、不取随机。
 *
 * ## 坐标与模型口径
 *
 * - 半长轴 a 单位 km；e ∈ [0, 1)；角度 deg；历元与查询时刻均为 UTC 毫秒戳（epoch 1970）。
 * - 平均角速度 n = √(μ / a³)，μ = 398600.4418 km³/s²（回源 observer_runtime.json constants.GM）。
 * - 开普勒方程 E − e·sinE = M 用 Newton 迭代，收敛线 1e-10 rad，迭代上限 50 次兜底。
 * - ECI → ECEF 只做地球自转 Rz(−ω_E·Δt)，ω_E = 7.2921159e-5 rad/s；不叠 J2 摄动、
 *   大气阻力、日月引力（与 pass_geometry.json assumptions 同口径：圆轨道、球面地球、零海拔）。
 * - 方位角 az 正北 0° 顺时针（东 90 / 南 180 / 西 270）；高度角 el 自地平线上正下负；
 *   与 `core/observer/ObserverProjection.kt` 天球分支同一套方位 / 高度约定，不另立轴系。
 *
 * ## 边界兜底
 *
 * 入参非有限值、半长轴非正、偏心率越界时统一钳回安全区间；任一退化情形不产 NaN 位置、
 * 不抛异常，斜距 / 方位落到零值兜底，交上层标记缺数据。
 */
object SatelliteOrbitMath {

    /** 地球引力常数 μ（km³/s²），回源 observer_runtime.json `constants.GM`（3.986004418e14 m³/s²）。 */
    const val GM_KM3_PER_S2: Double = 398600.4418

    /** 地球自转角速度 ω_E（rad/s），回源 observer_runtime.json `constants.OMEGA_E`。 */
    const val EARTH_OMEGA_RAD_PER_S: Double = 7.2921159e-5

    /** 开普勒方程迭代收敛线（rad）：任务口径 1e-10。 */
    const val KEPLER_TOL: Double = 1e-10

    /** 开普勒 Newton 迭代上限：偏心率近 1 时收敛慢，50 次后强制收口不卡死。 */
    const val KEPLER_MAX_ITER: Int = 50

    /** 偏心率安全上限：近圆到近抛物之间留余量，防止分母 1−e·cosE 退化。 */
    internal const val E_MAX: Double = 0.999

    /** 2π。 */
    internal const val TWO_PI: Double = 2.0 * Math.PI

    /**
     * 周期对照（新增兜底入口）：由半长轴复算二体周期（分钟），与目录 period_min 比对相对误差。
     *
     * 为什么独立结论类型：period_min 是只读参考值，字段缺失时无法做容差核对，必须落
     * [PeriodCheckResult.CatalogMissing] 显式缺件结论，不能再 assumeNotNull 跳过；
     * 纯函数——不读盘、不取时钟，目录值由接线层解析后以可空参数传入。
     *
     * @param aKm 半长轴 km（调用方已由 [OrbitalElements.fromCatalog] 收口为有限正值）
     * @param catalogPeriodMin 目录 period_min 原值（分钟）；null 表示字段缺失 / 非数值
     */
    fun periodCheck(aKm: Double, catalogPeriodMin: Double?): PeriodCheckResult {
        // aKm 非正 / 非有限时钳回地球半径，避免开方出 NaN；适用条件：上层漏收口的兜底防线。
        val safeA = if (aKm.isFinite() && aKm > 0.0) aKm else GlobeProjection.EARTH_RADIUS_KM
        val n = sqrt(GM_KM3_PER_S2 / (safeA * safeA * safeA))
        val ourPeriodMin = (2.0 * Math.PI / n) / 60.0
        val catalog = catalogPeriodMin ?: return PeriodCheckResult.CatalogMissing(
            "目录字段 period_min 缺失或非数值，无法做周期容差核对",
        )
        val relError = abs(ourPeriodMin - catalog) / catalog
        return PeriodCheckResult.Compared(ourPeriodMin, catalog, relError)
    }

    private fun abs(v: Double): Double = if (v < 0.0) -v else v
}

/**
 * 轨道六根数快照（不可变）。字段逐一对齐 satellites.json `orbit` 块；历元时刻由接线层
 * 把 ISO 字符串转成 UTC 毫秒戳后注入，core 本身不引日期解析库。
 *
 * @param aKm 半长轴 km（圆轨道即地心距；椭圆轨道为 a）
 * @param e 偏心率；0 为圆轨道，>0 为椭圆轨道
 * @param iDeg 轨道倾角 deg
 * @param raanDeg 升交点赤经 Ω deg
 * @param argpDeg 近地点幅角 ω deg
 * @param m0Deg 历元平近点角 M0 deg
 * @param epochUtcMillis 历元时刻 UTC 毫秒戳
 */
data class OrbitalElements(
    val aKm: Double,
    val e: Double,
    val iDeg: Double,
    val raanDeg: Double,
    val argpDeg: Double,
    val m0Deg: Double,
    val epochUtcMillis: Long,
) {
    companion object {
        /** 规范化工厂：非有限值与越界根数在此统一收口，不把非法值留给迭代分支。 */
        fun of(
            aKm: Double,
            e: Double,
            iDeg: Double,
            raanDeg: Double,
            argpDeg: Double,
            m0Deg: Double,
            epochUtcMillis: Long,
        ): OrbitalElements {
            val safeA = if (aKm.isFinite() && aKm > 0.0) aKm else GlobeProjection.EARTH_RADIUS_KM
            val safeE = if (e.isFinite()) e.coerceIn(0.0, SatelliteOrbitMath.E_MAX) else 0.0
            return OrbitalElements(
                aKm = safeA,
                e = safeE,
                iDeg = if (iDeg.isFinite()) iDeg else 0.0,
                raanDeg = if (raanDeg.isFinite()) raanDeg else 0.0,
                argpDeg = if (argpDeg.isFinite()) argpDeg else 0.0,
                m0Deg = if (m0Deg.isFinite()) m0Deg else 0.0,
                epochUtcMillis = epochUtcMillis,
            )
        }

        /**
         * 目录条目装配工厂（新增兜底入口，[of] 签名与行为不变）：接收接线层解析出的可空根数。
         *
         * 兜底口径：
         * - [sourceAvailable] = false 表示目录文件本身读不到（接线层 readText 返 null）→
         *   [OrbitEntryResult.Missing]，reason 说明目录缺件；适用条件：资产目录缺件。
         * - 任一必需根数为 null → [OrbitEntryResult.Missing]，reason 按入参次序点名首个
         *   缺失字段；适用条件：JSON 条目缺键 / 键值非数值。
         * - 字段非空但非有限：沿用 [of] 的钳回默认口径（a 落地球半径、e 落 0、角度落 0），
         *   不抛异常、不返 null。
         */
        fun fromCatalog(
            sourceAvailable: Boolean,
            aKm: Double?,
            e: Double?,
            iDeg: Double?,
            raanDeg: Double?,
            argpDeg: Double?,
            m0Deg: Double?,
            epochUtcMillis: Long?,
        ): OrbitEntryResult {
            // 目录级缺件优先于字段级缺件：文件都不在时不再逐条报字段。
            if (!sourceAvailable) {
                return OrbitEntryResult.Missing("目录文件 satellites.json 不可读（文件缺失或读取失败）")
            }
            // 逐字段直检兜底：首个缺失字段即落 Missing，reason 点名该字段；不用 !! 断言，缺件路径不抛异常。
            val a = aKm ?: return OrbitEntryResult.Missing("条目字段 a_km 缺失或非数值")
            val ecc = e ?: return OrbitEntryResult.Missing("条目字段 eccentricity 缺失或非数值")
            val inc = iDeg ?: return OrbitEntryResult.Missing("条目字段 inclination_deg 缺失或非数值")
            val raan = raanDeg ?: return OrbitEntryResult.Missing("条目字段 raan_deg 缺失或非数值")
            val argp = argpDeg ?: return OrbitEntryResult.Missing("条目字段 argp_deg 缺失或非数值")
            val m0 = m0Deg ?: return OrbitEntryResult.Missing("条目字段 m0_deg 缺失或非数值")
            val epoch = epochUtcMillis ?: return OrbitEntryResult.Missing("条目字段 epoch_millis 缺失或非数值")
            return OrbitEntryResult.Complete(of(a, ecc, inc, raan, argp, m0, epoch))
        }
    }
}

/**
 * 目录条目装配结论 sealed：目录 / 根数齐全给 [Complete]；目录不可读或必需根数缺失
 * 给 [Missing]。纯函数——不读盘、不解析 JSON、不取时钟，原始目录文本与字段值一律
 * 由接线层解析后以可空参数传入；缺件分支供测试显式断言，不再 assumeNotNull 跳过。
 */
sealed class OrbitEntryResult {
    /** 条目齐全：可直接构造轨道解算器。 */
    data class Complete(val elements: OrbitalElements) : OrbitEntryResult()

    /** 缺件：目录文件不可用或必需根数缺失；[reason] 点名缺哪一项。 */
    data class Missing(val reason: String) : OrbitEntryResult()
}

/**
 * 目录周期对照结论 sealed：目录给定周期可比对给 [Compared]；目录周期缺失给 [CatalogMissing]。
 *
 * 与 [OrbitEntryResult] 分工：条目根数缺失归条目装配结论；这里只管"参考周期"这一
 * 对照量缺件，避免把"造不出轨道"与"造得出但没目录值可比"混成一个分支。
 */
sealed class PeriodCheckResult {
    /** 可比对：[ourPeriodMin] 为本件复算周期（分钟），[catalogPeriodMin] 为目录原值，[relError] 为相对误差。 */
    data class Compared(
        val ourPeriodMin: Double,
        val catalogPeriodMin: Double,
        val relError: Double,
    ) : PeriodCheckResult()

    /** 目录周期缺失 / 非数值；[reason] 为可读缺因。 */
    data class CatalogMissing(val reason: String) : PeriodCheckResult()
}

/**
 * 任一时刻的轨道位置产物。
 *
 * @param xKm ECI/X km；@param yKm ECI/Y km；@param zKm ECI/Z km
 * @param radiusKm 地心距 r km
 * @param meanAnomalyDeg 该时刻平近点角 M deg
 * @param trueAnomalyDeg 真近点角 ν deg
 */
data class EciPosition(
    val xKm: Double,
    val yKm: Double,
    val zKm: Double,
    val radiusKm: Double,
    val meanAnomalyDeg: Double,
    val trueAnomalyDeg: Double,
)

/**
 * 观测者地平坐标产物。不可见（地平线以下 / 仰角不足阈值）也照常给方位、高度、斜距，
 * 不返 null、不留空白态；可见性阈值判定归 `SatelliteSkyView`，本件只出几何量。
 *
 * @param azDeg 世界地平方位角 deg（正北顺时针 0–360）
 * @param elDeg 世界地平高度角 deg（-90 ~ 90）
 * @param rangeKm 观测者到卫星斜距 km
 * @param aboveHorizon 是否在地平线以上（el > 0）
 */
data class AzAlt(
    val azDeg: Double,
    val elDeg: Double,
    val rangeKm: Double,
    val aboveHorizon: Boolean,
)

/**
 * 单星轨道解算器：持有一组六根数，纯函数式出位置与地平换算。
 *
 * 用法：`val orbit = SatelliteOrbit(elements)`；`orbit.positionAt(atMillis)` 取 ECI，
 * `orbit.altAz(observer, atMillis)` 取地平坐标。同一组数两次求解逐位相等。
 */
class SatelliteOrbit(val elements: OrbitalElements) {

    /** 查询时刻相对历元的秒数；历元非法回落 0。 */
    private fun elapsedSec(atUtcMillis: Long): Double {
        val dt = (atUtcMillis - elements.epochUtcMillis) / 1000.0
        return if (dt.isFinite()) dt else 0.0
    }

    /** 平近点角 M（rad）：M = M0 + n·Δt，折回 [0, 2π)。 */
    private fun meanAnomalyRad(atUtcMillis: Long): Double {
        val n = meanMotionRadPerSec()
        val m = Math.toRadians(elements.m0Deg) + n * elapsedSec(atUtcMillis)
        var wrapped = m % SatelliteOrbitMath.TWO_PI
        if (wrapped < 0.0) wrapped += SatelliteOrbitMath.TWO_PI
        return wrapped
    }

    /** 平均角速度 n = √(μ / a³) rad/s。 */
    fun meanMotionRadPerSec(): Double {
        val a = elements.aKm
        return sqrt(SatelliteOrbitMath.GM_KM3_PER_S2 / (a * a * a))
    }

    /**
     * 开普勒方程 E − e·sinE = M 的 Newton 迭代解（rad）。
     * 初值 E0 = M；每步 ΔE = (E − e·sinE − M) / (1 − e·cosE)；到 |ΔE| < 1e-10 收口。
     */
    fun solveEccentricAnomaly(meanAnomalyRad: Double): Double {
        val e = elements.e
        var E = meanAnomalyRad
        repeat(SatelliteOrbitMath.KEPLER_MAX_ITER) {
            val f = E - e * sin(E) - meanAnomalyRad
            val fp = 1.0 - e * cos(E)
            val dE = f / fp.coerceAtLeast(1e-9)
            E -= dE
            if (abs(dE) < SatelliteOrbitMath.KEPLER_TOL) return E
        }
        return E
    }

    /** 真近点角 ν：tan(ν/2) = √((1+e)/(1−e))·tan(E/2)；这里用 atan2 直接落象限。 */
    private fun trueAnomalyRad(eccentricAnomaly: Double): Double {
        val e = elements.e
        return atan2(
            sqrt(1.0 - e * e) * sin(eccentricAnomaly),
            cos(eccentricAnomaly) - e,
        )
    }

    /** ECI 位置（km）：近焦点坐标系 → 轨道坐标系（R3(Ω)·R1(i)·R3(ω)）。 */
    fun positionAt(atUtcMillis: Long): EciPosition {
        val m = meanAnomalyRad(atUtcMillis)
        val E = solveEccentricAnomaly(m)
        val nu = trueAnomalyRad(E)
        val r = elements.aKm * (1.0 - elements.e * cos(E))

        // 近焦点坐标：x' = r·cosν，y' = r·sinν，z' = 0。
        val px = r * cos(nu)
        val py = r * sin(nu)

        val om = Math.toRadians(elements.argpDeg)
        val inc = Math.toRadians(elements.iDeg)
        val raan = Math.toRadians(elements.raanDeg)

        // R3(ω)：近焦点 → 轨道面交点基架。
        val qx = px * cos(om) - py * sin(om)
        val qy = px * sin(om) + py * cos(om)
        // R1(i)：轨道面 → 赤道基架。
        val qy1 = qy * cos(inc)
        val qz1 = qy * sin(inc)
        // R3(Ω)：赤道基架 → ECI。
        val xEci = qx * cos(raan) - qy1 * sin(raan)
        val yEci = qx * sin(raan) + qy1 * cos(raan)
        val zEci = qz1

        return EciPosition(
            xKm = xEci,
            yKm = yEci,
            zKm = zEci,
            radiusKm = if (r.isFinite()) r else 0.0,
            meanAnomalyDeg = Math.toDegrees(m),
            trueAnomalyDeg = Math.toDegrees(nu),
        )
    }

    /** ECI 位置转 ECEF：Rz(−θ)，θ = ω_E·Δt；历元时刻 θ=0，两系重合。 */
    private fun toEcef(position: EciPosition, atUtcMillis: Long): Triple<Double, Double, Double> {
        val theta = SatelliteOrbitMath.EARTH_OMEGA_RAD_PER_S * elapsedSec(atUtcMillis)
        val ct = cos(theta)
        val st = sin(theta)
        val x = position.xKm * ct + position.yKm * st
        val y = -position.xKm * st + position.yKm * ct
        return Triple(x, y, position.zKm)
    }

    /**
     * 观测者地平换算：卫星 ECEF − 观测者 ECEF 得相对矢量 ρ，投影到站心 ENU 基架。
     * 观测者海拔取自 [Observer.altM]（米）；非有限查询时刻回落历元位置。
     */
    fun altAz(observer: Observer, atUtcMillis: Long): AzAlt {
        val sat = positionAt(atUtcMillis)
        val (sx, sy, sz) = toEcef(sat, atUtcMillis)

        val phi = Math.toRadians(observer.lat)
        val lam = Math.toRadians(observer.lng)
        val observerRadius = GlobeProjection.EARTH_RADIUS_KM + observer.altM / 1000.0

        val ox = observerRadius * cos(phi) * cos(lam)
        val oy = observerRadius * cos(phi) * sin(lam)
        val oz = observerRadius * sin(phi)

        val rx = sx - ox
        val ry = sy - oy
        val rz = sz - oz

        // 站心基架：东 e、北 n、天顶 u。
        val ex = -sin(lam)
        val ey = cos(lam)
        val en = 0.0
        val nx = -sin(phi) * cos(lam)
        val ny = -sin(phi) * sin(lam)
        val nz = cos(phi)
        val ux = cos(phi) * cos(lam)
        val uy = cos(phi) * sin(lam)
        val uz = sin(phi)

        val rhoEast = rx * ex + ry * ey + rz * en
        val rhoNorth = rx * nx + ry * ny + rz * nz
        val rhoUp = rx * ux + ry * uy + rz * uz
        val range = sqrt(rx * rx + ry * ry + rz * rz)

        if (range < 1e-9) {
            return AzAlt(0.0, 0.0, 0.0, false)
        }
        val el = Math.toDegrees(asinSafe(rhoUp / range))
        var az = Math.toDegrees(atan2(rhoEast, rhoNorth))
        if (az < 0.0) az += 360.0
        return AzAlt(
            azDeg = az,
            elDeg = el.coerceIn(-90.0, 90.0),
            rangeKm = range,
            aboveHorizon = el > 0.0,
        )
    }

    private fun asinSafe(v: Double): Double {
        val clamped = v.coerceIn(-1.0, 1.0)
        return asin(clamped)
    }

    private fun abs(v: Double): Double = if (v < 0.0) -v else v
}
