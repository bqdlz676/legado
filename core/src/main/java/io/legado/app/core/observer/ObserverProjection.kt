package io.legado.app.core.observer

import io.legado.app.core.globe.GlobeProjection
import io.legado.app.core.globe.GlobeVec3
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * 通用观测者内核 · Observer 值类型 + 四套同源投影双向换算 + 闭回一致性校验（纯 JVM，零平台依赖）。
 *
 * ## 定位（D-15 通用口径，`docs/派单队列.md:1334`）
 *
 * 相对论卫星那套「真实观测者」不是专题特例，而是全项目空间性专题的统一口径：同一个
 * [Observer] 快照派生四套投影——球面（地球仪）、平面（墨卡托 / 等经纬）、天球（地平
 * 方位 / 高度 / 距离）、第一人称地形（地平线几何 + 视野地面采样）。切换视角只换投影与
 * 镜头，不改数据；同一实体在四套视角反算回的经纬度必须一致（验收硬线误差 < 0.01°）。
 *
 * ## 职责边界
 *
 * - 本件只做几何与换算：经纬度 ↔ 屏幕 / 天球 / 地平坐标，正反双向，纯函数确定性。
 * - 不做渲染、不读传感器、不联网、不读系统时钟、不取随机、不引日期库；utcMillis 只由
 *   入参快照携带。
 * - 既有件复用（撞车三查结论，不重造）：球面单位向量 / 大圆夹角 / 弧长 / 背面深度容差
 *   复用 `core/globe/GlobeProjection.kt`；天球 J2000 赤道 → 地平换算归
 *   `core/sky/CelestialCoordinateSolver.kt`（星历域），本件天球分支只做观测者到地面 /
 *   目标点的地平几何，两条链路互不读写。
 *
 * ## 坐标约定（对齐 [GlobeProjection] 口径，不另立轴系）
 *
 * - 纬度 lat ∈ [-90, 90]（北正南负）；经度 lng ∈ (-180, 180]（东经正西经负）。
 * - 方位角 az：正北 0°，顺时针计量——东 90 / 南 180 / 西 270。
 * - 高度角 el：-90 ~ 90，自地平线仰角，上正下负。
 * - 朝向 heading：罗盘方位 0–360；俯仰 pitch：-90 ~ 90 上仰为正；横滚 roll：(-180, 180]。
 */

/** 观测者来源：GPS 定位 / 手工录入 / 传感器（罗盘陀螺仪）。 */
enum class ObserverSource {
    /** 卫星定位。 */
    GPS,

    /** 手工拖动 / 手工录入（缺传感器降级后的落位）。 */
    MANUAL,

    /** 罗盘 / 陀螺仪等姿态传感器。 */
    SENSOR,
}

/** 经纬度单点（不可变）；与 globe 包向量类型分工：本件只持二维经纬。 */
data class ObserverLatLng(val lat: Double, val lng: Double)

/**
 * 唯一观测者模型（不可变快照）。
 *
 * @param lat 地理纬度（度，[-90,90]，越界钳回）
 * @param lng 地理经度（度，(-180,180]，跨 180° 经线自动折回）
 * @param altM 海拔（米，非有限值回落 0）
 * @param utcMillis 观测时刻 UTC 毫秒戳（epoch 1970-01-01）；由入参给定，本件不读时钟
 * @param headingDeg 朝向角（度，[0,360)，正北顺时针）
 * @param pitchDeg 俯仰角（度，[-90,90]，上仰正）
 * @param rollDeg 横滚角（度，(-180,180]）
 * @param source 定位 / 姿态来源枚举
 */
data class Observer(
    val lat: Double,
    val lng: Double,
    val altM: Double,
    val utcMillis: Long,
    val headingDeg: Double,
    val pitchDeg: Double,
    val rollDeg: Double,
    val source: ObserverSource,
) {

    /** 派生新时刻快照（只换 utcMillis，位置姿态原样保留）。 */
    fun withUtc(utcMillis: Long): Observer = copy(utcMillis = utcMillis)

    /** 派生新姿态快照（只换朝向 / 俯仰 / 横滚，入口归一化后落位）。 */
    fun withOrientation(headingDeg: Double, pitchDeg: Double, rollDeg: Double): Observer =
        copy(
            headingDeg = GeoMath.wrap360(headingDeg),
            pitchDeg = GeoMath.clampPitch(pitchDeg),
            rollDeg = GeoMath.wrapRoll(rollDeg),
        )

    /** 派生新位置快照（只换纬度 / 经度 / 海拔，入口归一化后落位）。 */
    fun withPosition(lat: Double, lng: Double, altM: Double): Observer =
        copy(
            lat = GeoMath.clampLat(lat),
            lng = GeoMath.wrapLng(lng),
            altM = GeoMath.finiteAlt(altM),
        )

    companion object {
        /** 缺省观测者：赤道 / 本初子午线 / 海平面 / 手工来源；姿态全零。 */
        val DEFAULT: Observer =
            Observer(0.0, 0.0, 0.0, 0L, 0.0, 0.0, 0.0, ObserverSource.MANUAL)

        /** 规范化工厂：入参越界 / 非有限值在此统一收口，不把非法值留给投影分支。 */
        fun of(
            lat: Double,
            lng: Double,
            altM: Double,
            utcMillis: Long,
            headingDeg: Double,
            pitchDeg: Double,
            rollDeg: Double,
            source: ObserverSource,
        ): Observer = DEFAULT.copy(
            lat = GeoMath.clampLat(lat),
            lng = GeoMath.wrapLng(lng),
            altM = GeoMath.finiteAlt(altM),
            utcMillis = utcMillis,
            headingDeg = GeoMath.wrap360(headingDeg),
            pitchDeg = GeoMath.clampPitch(pitchDeg),
            rollDeg = GeoMath.wrapRoll(rollDeg),
            source = source,
        )
    }
}

/** 经纬共享纯数学小工具：角度归一、球面三角 destination 公式；不持有任何状态。 */
internal object GeoMath {

    /** 闭回一致性容差（度）：D-15 验收硬线 < 0.01°。 */
    const val ROUNDTRIP_TOL_DEG: Double = 0.01

    /** 角度比较 / 退化判定容差（度）。 */
    const val EPS_DEG: Double = 1e-9

    fun clampLat(lat: Double): Double =
        if (lat.isNaN() || lat.isInfinite()) 0.0 else lat.coerceIn(-90.0, 90.0)

    fun wrapLng(lng: Double): Double {
        if (!lng.isFinite()) return 0.0
        var l = lng % 360.0
        if (l > 180.0) l -= 360.0
        if (l <= -180.0) l += 360.0
        return l
    }

    fun wrap360(deg: Double): Double {
        if (!deg.isFinite()) return 0.0
        var d = deg % 360.0
        if (d < 0.0) d += 360.0
        return d
    }

    fun clampPitch(deg: Double): Double =
        if (deg.isNaN() || deg.isInfinite()) 0.0 else deg.coerceIn(-90.0, 90.0)

    fun wrapRoll(deg: Double): Double {
        if (!deg.isFinite()) return 0.0
        var d = deg % 360.0
        if (d > 180.0) d -= 360.0
        if (d <= -180.0) d += 360.0
        return d
    }

    fun finiteAlt(altM: Double): Double =
        if (altM.isNaN() || altM.isInfinite()) 0.0 else altM

    /**
     * 经度解绕：把目标经度折算到参考经度附近的连续值，跨 180° 经线不在换日线断线。
     * 返回值可能落在 [-180,180] 之外的连续支；反投影时再 [wrapLng] 折回主支。
     */
    fun unwrapLng(targetLng: Double, refLng: Double): Double {
        if (!targetLng.isFinite() || !refLng.isFinite()) return 0.0
        var l = targetLng
        while (l - refLng > 180.0) l -= 360.0
        while (l - refLng < -180.0) l += 360.0
        return l
    }

    /** 大圆初始方位角（度，正北顺时针）；起终点重合时记 0。 */
    fun bearingDeg(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double {
        val φ1 = aLat * GlobeProjection.DEG2RAD
        val φ2 = bLat * GlobeProjection.DEG2RAD
        val Δλ = (bLng - aLng) * GlobeProjection.DEG2RAD
        val y = sin(Δλ) * cos(φ2)
        val x = cos(φ1) * sin(φ2) - sin(φ1) * cos(φ2) * cos(Δλ)
        if (abs(x) < EPS_DEG && abs(y) < EPS_DEG) return 0.0
        return wrap360(atan2(y, x) * GlobeProjection.RAD2DEG)
    }

    /**
     * 球面 destination 公式：由起点、方位角、大圆距离反推终点经纬度（sky / 地形两分支共用）。
     * δ = 距离 / 地球半径（弧度）；终点高度不参与经纬反解，交上层另行插值。
     */
    fun destinationPoint(lat: Double, lng: Double, azDeg: Double, rangeKm: Double): ObserverLatLng {
        val φ1 = lat * GlobeProjection.DEG2RAD
        val λ1 = lng * GlobeProjection.DEG2RAD
        val θ = wrap360(azDeg) * GlobeProjection.DEG2RAD
        val δ = (rangeKm / GlobeProjection.EARTH_RADIUS_KM).coerceAtLeast(0.0)
        val φ2 = asin(
            (sin(φ1) * cos(δ) + cos(φ1) * sin(δ) * cos(θ)).coerceIn(-1.0, 1.0),
        )
        val λ2 = λ1 + atan2(
            sin(θ) * sin(δ) * cos(φ1),
            cos(δ) - sin(φ1) * sin(φ2),
        )
        return ObserverLatLng(
            lat = φ2 * GlobeProjection.RAD2DEG,
            lng = wrapLng(λ2 * GlobeProjection.RAD2DEG),
        )
    }

    /** 两点平面经纬误差（度）：纬差 + 经度差（折回主支后取短弧）， hypot 合成。 */
    fun coordinateErrorDeg(a: ObserverLatLng, b: ObserverLatLng): Double {
        val dLat = a.lat - b.lat
        val dLng = wrapLng(a.lng - b.lng)
        return sqrt(dLat * dLat + dLng * dLng)
    }

    private fun abs(v: Double): Double = if (v < 0.0) -v else v
}

// ───────────────────────────── 投影一 · 球面（地球仪） ─────────────────────────────

/**
 * 球面投影：以观测者所在球面点为视心，把目标经纬度投影到视圆面（正交 / 透视两态），
 * 带背面半球剔除判定；反投影由视圆面坐标回到经纬度。
 *
 * 视心基架：观测者径向为屏幕法线（+Z，朝相机），东向为屏幕 X，北向为屏幕 Y；
 * 目标在背面半球（z < -eps）记不可见，反投影圆盘外 / 退化光线返回 null，由上层回退。
 */
object SphereProjection {

    /** 单点球面投影结果。 */
    data class SpherePoint(
        /** 圆盘归一 X（[-1,1] 邻域；透视态随深度缩放）。 */
        val nx: Double,
        /** 圆盘归一 Y（上正下负）。 */
        val ny: Double,
        /** 深度：>0 正面朝相机，<0 背面；对齐 [GlobeProjection.DEPTH_EPS] 容差。 */
        val depth: Double,
        /** 是否正面半球可见（背面剔除结论）。 */
        val visible: Boolean,
    )

    /**
     * 正向：经纬度 → 视圆面坐标。
     *
     * @param observer 观测者快照（视心取其经纬度）
     * @param target 目标经纬度
     * @param perspective true = 透视投影（相机距离 [distanceRatio] 倍球半径）；false = 正交
     * @param distanceRatio 相机距离 / 球半径，仅透视态生效；钳到 ≥1.0
     */
    fun project(
        observer: Observer,
        target: ObserverLatLng,
        perspective: Boolean = false,
        distanceRatio: Double = 3.2,
    ): SpherePoint {
        val up = GlobeProjection.direction(observer.lat, observer.lng)
        val (east, north) = basis(up)
        val t = GlobeProjection.direction(target.lat, target.lng)
        val x = t.dot(east)
        val y = t.dot(north)
        val z = t.dot(up)

        var sx = x
        var sy = y
        if (perspective) {
            val d = distanceRatio.coerceAtLeast(1.0)
            val denom = (d - z).coerceAtLeast(1e-6)
            val f = d / denom
            sx = x * f
            sy = y * f
        }
        return SpherePoint(sx, sy, z, z > -GlobeProjection.DEPTH_EPS)
    }

    /**
     * 反向：视圆面坐标 → 经纬度。圆盘外 / 光线与球无交点 / 非有限输入返回 null
     * （对齐 GlobeProjection.unproject 口径，不凭空造点位）。
     */
    fun unproject(
        observer: Observer,
        nx: Double,
        ny: Double,
        perspective: Boolean = false,
        distanceRatio: Double = 3.2,
    ): ObserverLatLng? {
        if (!nx.isFinite() || !ny.isFinite()) return null
        val up = GlobeProjection.direction(observer.lat, observer.lng)
        val (east, north) = basis(up)

        val dir: GlobeVec3
        if (!perspective) {
            val r2 = nx * nx + ny * ny
            if (r2 > 1.0 + GeoMath.EPS_DEG) return null
            val nz = sqrt((1.0 - r2).coerceAtLeast(0.0))
            dir = east * nx + north * ny + up * nz
        } else {
            val d = distanceRatio.coerceAtLeast(1.0)
            val cam = up * d
            val ray = (east * nx + north * ny - up).normalize()
            val b = cam.dot(ray)
            val c = cam.lengthSquared() - 1.0
            val disc = b * b - c
            if (disc < 0.0) return null
            val t = -b - sqrt(disc)
            if (t <= 0.0) return null
            dir = (cam + ray * t).normalize()
        }
        val (lat, lng) = GlobeProjection.latLng(dir)
        return ObserverLatLng(lat, lng)
    }

    /** 视心基架：东向 / 北向；极点附近东向退化时退化为固定正交基架，不产零向量。 */
    private fun basis(up: GlobeVec3): Pair<GlobeVec3, GlobeVec3> {
        val eastRaw = GlobeVec3.UNIT_Y.cross(up)
        if (eastRaw.lengthSquared() < 1e-18) {
            return GlobeVec3.UNIT_X to GlobeVec3.UNIT_Y
        }
        val east = eastRaw.normalize()
        val north = up.cross(east).normalize()
        return east to north
    }
}

// ───────────────────────────── 投影二 · 平面（2D 地图） ─────────────────────────────

/** 平面投影法：墨卡托 / 等经纬（Plate Carrée）。 */
enum class PlaneCrs { MERCATOR, EQUIRECT }

/**
 * 平面投影：经纬度 ↔ 二维平面坐标。经度先按观测者参考经度解绕，跨 180° 经线连续不断线；
 * 反投影折回 (-180,180] 主支。
 */
object PlaneProjection {

    /** 墨卡托纬度截断（度）：±90° 处 y → ∞，截到 89.9° 避免对数发散；极区交上层球面 / 天球。 */
    const val MERCATOR_LAT_LIMIT_DEG: Double = 89.9

    /** 单点平面投影结果。 */
    data class PlanePoint(
        /** 平面 X（墨卡托为弧度经度；等经纬为度经度，已解绕）。 */
        val x: Double,
        /** 平面 Y（墨卡托为等角圆柱纬度对数；等经纬为纬度度）。 */
        val y: Double,
        /** 解绕后的连续经度（度），供上层沿连续支铺设折线。 */
        val unwrappedLng: Double,
        val crs: PlaneCrs,
    )

    /** 正向：经纬度 → 平面坐标；[crs] 择墨卡托或等经纬。 */
    fun project(observer: Observer, target: ObserverLatLng, crs: PlaneCrs): PlanePoint {
        val unwrapped = GeoMath.unwrapLng(target.lng, observer.lng)
        return when (crs) {
            PlaneCrs.MERCATOR -> {
                val latC = target.lat.coerceIn(-MERCATOR_LAT_LIMIT_DEG, MERCATOR_LAT_LIMIT_DEG)
                val latRad = latC * GlobeProjection.DEG2RAD
                val y = ln(tan(PI / 4.0 + latRad / 2.0))
                PlanePoint(unwrapped * GlobeProjection.DEG2RAD, y, unwrapped, crs)
            }
            PlaneCrs.EQUIRECT -> PlanePoint(unwrapped, target.lat, unwrapped, crs)
        }
    }

    /** 反向：平面坐标 → 经纬度；[crs] 须与正向一致。 */
    fun unproject(x: Double, y: Double, crs: PlaneCrs): ObserverLatLng? {
        if (!x.isFinite() || !y.isFinite()) return null
        return when (crs) {
            PlaneCrs.MERCATOR -> {
                val lat = (2.0 * atan(exp(y)) - PI / 2.0) * GlobeProjection.RAD2DEG
                ObserverLatLng(
                    lat = lat.coerceIn(-90.0, 90.0),
                    lng = GeoMath.wrapLng(x * GlobeProjection.RAD2DEG),
                )
            }
            PlaneCrs.EQUIRECT -> ObserverLatLng(
                lat = GeoMath.clampLat(y),
                lng = GeoMath.wrapLng(x),
            )
        }
    }
}

// ───────────────────────────── 投影三 · 天球（地平坐标系） ─────────────────────────────

/**
 * 天球投影：以观测者位置建立局部地平坐标系，目标点 → 方位角 az / 高度角 el / 距离
 * rangeKm；并按观测者 heading / pitch 折出相对手机姿态的设备坐标。反解由 az / el /
 * rangeKm 回到经纬度。
 *
 * 边界：本件只做观测者 ↔ 地面 / 目标点的地平几何；恒星 J2000 赤道坐标、恒星时、折射
 * 修正归 `core/sky/CelestialCoordinateSolver.kt`，不在此重复实现。
 */
object SkyProjection {

    /** 单点天球地平结果。 */
    data class SkyPoint(
        /** 世界地平方位角（度，正北顺时针 0–360）。 */
        val azDeg: Double,
        /** 世界地平高度角（度，-90 ~ 90）。 */
        val elDeg: Double,
        /** 大圆距离（km）。 */
        val rangeKm: Double,
        /** 相对设备朝向的方位角（az − heading，[0,360)）；缺传感器降级后等同世界 az。 */
        val deviceAzDeg: Double,
        /** 相对设备俯仰的高度角（el − pitch）；缺传感器降级后等同世界 el。 */
        val deviceElDeg: Double,
    )

    /**
     * 正向：目标经纬度（可带目标海拔）→ 地平 az / el / 距离。
     * 高度角按两点高差与距离的直线仰角计算（低精度几何近似，不叠加大气折射与地形遮蔽）。
     */
    fun horizon(observer: Observer, target: ObserverLatLng, targetAltM: Double = 0.0): SkyPoint {
        val rangeKm = GlobeProjection.arcKm(
            GlobeProjection.direction(observer.lat, observer.lng),
            GlobeProjection.direction(target.lat, target.lng),
        )
        val az = GeoMath.bearingDeg(observer.lat, observer.lng, target.lat, target.lng)
        val el = if (rangeKm > GeoMath.EPS_DEG) {
            val rangeM = rangeKm * 1000.0
            atan2(targetAltM - observer.altM, rangeM) * GlobeProjection.RAD2DEG
        } else {
            0.0
        }
        val deviceAz = GeoMath.wrap360(az - observer.headingDeg)
        val deviceEl = (el - observer.pitchDeg).coerceIn(-90.0, 90.0)
        return SkyPoint(az, el, rangeKm, deviceAz, deviceEl)
    }

    /**
     * 反向：地平 az / el / rangeKm → 目标经纬度。高度角只用于视线俯仰，不参与经纬反解；
     * rangeKm ≤ 0 时退回观测者自身位置，不产 NaN 终点。
     */
    fun unhorizon(observer: Observer, azDeg: Double, elDeg: Double, rangeKm: Double): ObserverLatLng {
        if (rangeKm <= GeoMath.EPS_DEG || !rangeKm.isFinite()) {
            return ObserverLatLng(observer.lat, observer.lng)
        }
        return GeoMath.destinationPoint(observer.lat, observer.lng, azDeg, rangeKm)
    }
}

// ───────────────────────── 投影四 · 第一人称地形（地平线几何） ─────────────────────────

/**
 * 第一人称地形几何：海拔决定的几何地平线俯角 / 视距、视野内地面采样点、曲率遮蔽判定。
 * 只给几何量，不读高程场、不做晕渲与隆起位移（地形高度场归 `core/globe/TerrainElevationField.kt`）。
 */
object TerrainProjection {

    /** 单点地面采样结果。 */
    data class TerrainSample(
        val lat: Double,
        val lng: Double,
        /** 采样方位角（度，正北顺时针）。 */
        val azDeg: Double,
        /** 距观测者大圆距离（km）。 */
        val rangeKm: Double,
        /** 几何视线高度角（度；未叠地形遮蔽）。 */
        val elDeg: Double,
        /** 是否在曲率地平线以内可见。 */
        val visible: Boolean,
    )

    /**
     * 几何地平线俯角（度，负值）：海拔 h 处视线与地球切平面的夹角。
     * dip = −acos(R / (R + h))；海平面 h=0 → 0°；高度越大俯角越深。
     */
    fun horizonDipDeg(altM: Double): Double {
        val h = GeoMath.finiteAlt(altM)
        val r = GlobeProjection.EARTH_RADIUS_KM * 1000.0
        val ratio = (r / (r + h)).coerceIn(-1.0, 1.0)
        return -acos(ratio) * GlobeProjection.RAD2DEG
    }

    /** 几何地平线斜距（km）：sqrt((R+h)² − R²)；海平面视距记 0。 */
    fun horizonRangeKm(altM: Double): Double {
        val h = GeoMath.finiteAlt(altM)
        val r = GlobeProjection.EARTH_RADIUS_KM
        val hKm = h / 1000.0
        return sqrt((r + hKm) * (r + hKm) - r * r).coerceAtLeast(0.0)
    }

    /** 沿方位角 / 距离采一个地面点（destination 公式）；距离 ≤0 退回观测者自身。 */
    fun sampleGround(observer: Observer, azDeg: Double, rangeKm: Double): ObserverLatLng =
        GeoMath.destinationPoint(observer.lat, observer.lng, azDeg, rangeKm)

    /** 曲率遮蔽判定：视线高度角低于几何地平线俯角 → 被地球曲率挡在以下。 */
    fun isBelowCurvature(elDeg: Double, altM: Double): Boolean {
        if (!elDeg.isFinite()) return true
        return elDeg < horizonDipDeg(altM) + GeoMath.EPS_DEG
    }

    /**
     * 视野内地面采样：以 [azCenterDeg] 为中线、[fovDeg] 为水平张角，在给定距离序列上
     * 均匀扫方位并逐点落经纬；超出地平线视距的点记 visible=false，不剔除出返回序列。
     */
    fun groundSamples(
        observer: Observer,
        azCenterDeg: Double,
        fovDeg: Double,
        rangesKm: List<Double>,
    ): List<TerrainSample> {
        if (rangesKm.isEmpty()) return emptyList()
        val half = fovDeg / 2.0
        val horizonRange = horizonRangeKm(observer.altM)
        return rangesKm.flatMap { range ->
            val safeRange = if (range.isFinite()) range.coerceAtLeast(0.0) else 0.0
            (-1..1).map { k ->
                val az = GeoMath.wrap360(azCenterDeg + k * half)
                val point = sampleGround(observer, az, safeRange)
                val el = if (safeRange > GeoMath.EPS_DEG) {
                    atan2(-observer.altM, safeRange * 1000.0) * GlobeProjection.RAD2DEG
                } else 0.0
                TerrainSample(
                    lat = point.lat,
                    lng = point.lng,
                    azDeg = az,
                    rangeKm = safeRange,
                    elDeg = el,
                    visible = safeRange <= horizonRange && !isBelowCurvature(el, observer.altM),
                )
            }
        }
    }
}

// ───────────────────────────── 一致性校验与传感器兜底 ─────────────────────────────

/**
 * 四套投影闭回一致性校验：同一观测者、同一目标，逐套正向 → 反向，比对反算经纬误差；
 * 可达性缺失（背面 / 圆盘外 / 退化距离）单独记 reachable=false，不混进数值误差。
 */
object ObserverConsistency {

    /** 单套投影闭回结论。 */
    data class ProjectionRoundtrip(
        /** 投影名（sphere / plane-mercator / plane-equirect / sky）。 */
        val name: String,
        /** 该套反演是否可达；false 时 errorDeg 记 NaN。 */
        val reachable: Boolean,
        /** 反算经纬与原目标的平面误差（度）。 */
        val errorDeg: Double,
    )

    /** 整体一致性报告。 */
    data class ConsistencyReport(
        val entries: List<ProjectionRoundtrip>,
        /** 可达套中的最大误差（度）；全不可达记 NaN。 */
        val maxErrorDeg: Double,
        /** 验收结论：全部可达且最大误差 < [GeoMath.ROUNDTRIP_TOL_DEG]。 */
        val passed: Boolean,
    )

    /** 跑四套投影闭回；纯函数确定性，同输入逐位一致。 */
    fun check(observer: Observer, target: ObserverLatLng): ConsistencyReport {
        val entries = listOf(
            sphereRoundtrip(observer, target),
            planeRoundtrip(observer, target, PlaneCrs.MERCATOR),
            planeRoundtrip(observer, target, PlaneCrs.EQUIRECT),
            skyRoundtrip(observer, target),
        )
        val finite = entries.filter { it.reachable }.map { it.errorDeg }
        val maxError = if (finite.isEmpty()) Double.NaN else finite.max()
        val passed = entries.all { it.reachable } && maxError < GeoMath.ROUNDTRIP_TOL_DEG
        return ConsistencyReport(entries, maxError, passed)
    }

    private fun sphereRoundtrip(observer: Observer, target: ObserverLatLng): ProjectionRoundtrip {
        val p = SphereProjection.project(observer, target)
        if (!p.visible) return ProjectionRoundtrip("sphere", reachable = false, Double.NaN)
        val back = SphereProjection.unproject(observer, p.nx, p.ny)
            ?: return ProjectionRoundtrip("sphere", reachable = false, Double.NaN)
        return ProjectionRoundtrip("sphere", true, GeoMath.coordinateErrorDeg(target, back))
    }

    private fun planeRoundtrip(
        observer: Observer,
        target: ObserverLatLng,
        crs: PlaneCrs,
    ): ProjectionRoundtrip {
        val p = PlaneProjection.project(observer, target, crs)
        val back = PlaneProjection.unproject(p.x, p.y, crs)
            ?: return ProjectionRoundtrip(crs.name.lowercase(), reachable = false, Double.NaN)
        return ProjectionRoundtrip(crs.name.lowercase(), true, GeoMath.coordinateErrorDeg(target, back))
    }

    private fun skyRoundtrip(observer: Observer, target: ObserverLatLng): ProjectionRoundtrip {
        val sky = SkyProjection.horizon(observer, target)
        if (sky.rangeKm <= GeoMath.EPS_DEG) {
            return ProjectionRoundtrip("sky", reachable = false, Double.NaN)
        }
        val back = SkyProjection.unhorizon(observer, sky.azDeg, sky.elDeg, sky.rangeKm)
        return ProjectionRoundtrip("sky", true, GeoMath.coordinateErrorDeg(target, back))
    }
}

/**
 * 无传感器兜底：heading / pitch 缺失（非有限值）时按 manual 落位——姿态归零、来源改
 * MANUAL，返回可用观测者；四套投影仍全部可调用，天球设备坐标退化为世界地平坐标。
 * 全程不返 null、不抛异常；降级原因逐条进 notes 供上层提示。
 */
object ObserverFallback {

    /** 兜底后的观测者 + 降级标记与备注。 */
    data class FallbackObserver(
        val observer: Observer,
        /** 是否发生过降级（true = 原姿态缺失被回填）。 */
        val degraded: Boolean,
        val notes: List<String>,
    )

    /** 入口：原始快照 → 规范化可用快照；传感器姿态非法即回落手工口径。 */
    fun noSensorFallback(raw: Observer): FallbackObserver {
        val notes = mutableListOf<String>()
        var heading = raw.headingDeg
        var pitch = raw.pitchDeg
        var roll = raw.rollDeg
        var source = raw.source

        val orientationMissing = !heading.isFinite() || !pitch.isFinite()
        if (orientationMissing) {
            notes += "朝向 / 俯仰非有限（缺罗盘 / 陀螺仪），按 manual 回填 heading=0、pitch=0"
            heading = 0.0
            pitch = 0.0
            roll = if (roll.isFinite()) roll else 0.0
            source = ObserverSource.MANUAL
        }
        if (!roll.isFinite()) {
            notes += "横滚非有限，回填 roll=0"
            roll = 0.0
        }

        val observer = raw.copy(
            lat = GeoMath.clampLat(raw.lat),
            lng = GeoMath.wrapLng(raw.lng),
            altM = GeoMath.finiteAlt(raw.altM),
            headingDeg = GeoMath.wrap360(heading),
            pitchDeg = GeoMath.clampPitch(pitch),
            rollDeg = GeoMath.wrapRoll(roll),
            source = source,
        )
        return FallbackObserver(observer, notes.isNotEmpty(), notes.toList())
    }
}
