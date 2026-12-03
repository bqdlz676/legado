package io.legado.app.core.globe.scene

import io.legado.app.core.globe.GlobeProjection
import io.legado.app.core.globe.GlobeVec3
import io.legado.app.core.terrain.FirstPersonHorizon
import io.legado.app.core.terrain.HorizonObservation
import io.legado.app.core.terrain.TerrainLatLng
import io.legado.app.core.terrain.TerrainSampler
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 第一人称地平线 → 球面弧投影内核（纯 JVM，不画图、不读传感器）。
 *
 * ## 定位
 *
 * 把 [FirstPersonHorizon] 扫出的视线仰角序列，逐点落到同一个地球球面上：每个视线点按
 * 方位角 + 大圆距离反解经纬，再按该点地形高程贴到球面径向位置，出「站在某点朝某方位
 * 的地平线弧」点列。几何复用 `core/terrain` 既有 destination / bearing 口径，不另立轴系。
 *
 * ## 观测者海拔口径
 *
 * 观测者眼高海拔 = 地形采样高程 + 身高；身高参数化，默认 1.7 m（成人站立视高，与
 * [FirstPersonHorizon.DEFAULT_EYE_HEIGHT_M] 同口径）。采样缺瓦回 0f 时眼高仍保留，
 * 不出现负眼高。
 *
 * ## 边界兜底
 *
 * 视线序列为空（非法步长 / 量程、姿态全缺）时弧点列为空、端点方位角记 null，原因进
 * [HorizonArc.notes]；场景装配层据此把该项记 null + reason，不留空白态、不抛穿透。
 */
class HorizonOnGlobe(
    /** 高程采样器：与位移层、2D 晕渲同一份服务。 */
    private val sampler: TerrainSampler,
    /** 观测者身高（米）：叠加在采样高程之上；默认 1.7 m。 */
    private val eyeHeightM: Double = DEFAULT_EYE_HEIGHT_M,
    /** 视线取样步长（km）：透传给内部 [FirstPersonHorizon]。 */
    private val stepKm: Double = FirstPersonHorizon.DEFAULT_STEP_KM,
    /** 视线最大量程（km）：透传给内部 [FirstPersonHorizon]。 */
    private val maxRangeKm: Double = FirstPersonHorizon.DEFAULT_RANGE_KM,
) {

    companion object {
        /** 默认身高（米）：成人站立视高 1.7m，对齐 FirstPersonHorizon 口径。 */
        const val DEFAULT_EYE_HEIGHT_M: Double = 1.7

        /** 方位角 / 距离退化阈值：距离 ≤ 该值（km）不反解终点，回观测者自身。 */
        private const val RANGE_EPS_KM: Double = 1e-9
    }

    /** 内部视线扫描器；本件只做球面落点投影，遮蔽 / 仰角判定归它。 */
    private val horizon = FirstPersonHorizon(
        sampler = sampler,
        eyeHeightM = eyeHeightM,
        stepKm = stepKm,
        maxRangeKm = maxRangeKm,
    )

    /**
     * 观测者眼高海拔（米）：采样高程 + 身高；非有限采样值按 0 兜底。
     * 供场景摘要与地平弧端点高度标注读取。
     */
    fun observerAltitudeM(observation: HorizonObservation, zoom: Int): Double {
        val ground = sampler.elevationAt(observation.lng, observation.lat, zoom)
        val safeGround = if (ground.isFinite()) ground.toDouble() else 0.0
        val safeEye = if (eyeHeightM.isFinite() && eyeHeightM >= 0.0) eyeHeightM else DEFAULT_EYE_HEIGHT_M
        return safeGround + safeEye
    }

    /**
     * 地平弧投影入口：观测者 + 朝向 → 球面点列。
     *
     * 逐点：视线样本（方位角 az、大圆距离 rangeKm、地形高程）→ destination 反解经纬 →
     * [GlobeSpheroid.toCartesian] 按地形高程落球面。端点方位角由观测者到末点正向方位角
     * 复算（验收硬线③：与输入朝向一致，容差 0.5°）。
     */
    fun arc(observation: HorizonObservation, zoom: Int): HorizonArc {
        val result = horizon.scan(observation, zoom)
        val points = ArrayList<GlobeVec3>(result.samples.size)
        var endpointAz: Double? = null

        for (sample in result.samples) {
            if (sample.rangeKm <= RANGE_EPS_KM) continue
            val dest = destination(observation.lat, observation.lng, sample.azDeg, sample.rangeKm)
            points += GlobeSpheroid.toCartesian(dest.lng, dest.lat, sample.terrainElevM.toDouble())
        }

        if (points.isNotEmpty()) {
            val last = GlobeSpheroid.fromCartesian(points.last())
            endpointAz = bearing(observation.lat, observation.lng, last.latDeg, last.lngDeg)
        }

        return HorizonArc(
            points = points.toList(),
            endpointAzDeg = endpointAz,
            observerAltM = observerAltitudeM(observation, zoom),
            degraded = result.degraded,
            notes = result.notes,
        )
    }

    // ─────────────────────────── 内部球面几何 ───────────────────────────

    /** 球面 destination 公式：起点 + 方位角 + 大圆距离 → 终点经纬（对齐 FirstPersonHorizon 口径）。 */
    private fun destination(lat: Double, lng: Double, azDeg: Double, rangeKm: Double): TerrainLatLng {
        val φ1 = lat.coerceIn(-90.0, 90.0) * GlobeProjection.DEG2RAD
        val λ1 = lng * GlobeProjection.DEG2RAD
        val θ = wrap360(azDeg) * GlobeProjection.DEG2RAD
        val δ = (rangeKm / GlobeProjection.EARTH_RADIUS_KM).coerceAtLeast(0.0)
        val φ2 = asinSafe(
            (sin(φ1) * cos(δ) + cos(φ1) * sin(δ) * cos(θ)).coerceIn(-1.0, 1.0),
        )
        val λ2 = λ1 + atan2(
            sin(θ) * sin(δ) * cos(φ1),
            cos(δ) - sin(φ1) * sin(φ2),
        )
        return TerrainLatLng(
            lat = φ2 * GlobeProjection.RAD2DEG,
            lng = wrapLng(λ2 * GlobeProjection.RAD2DEG),
        )
    }

    /** 正向方位角（度，正北顺时针）；起终点重合返回 0，不产 NaN。 */
    private fun bearing(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double {
        val φ1 = aLat * GlobeProjection.DEG2RAD
        val φ2 = bLat * GlobeProjection.DEG2RAD
        val Δλ = (bLng - aLng) * GlobeProjection.DEG2RAD
        val y = sin(Δλ) * cos(φ2)
        val x = cos(φ1) * sin(φ2) - sin(φ1) * cos(φ2) * cos(Δλ)
        if (atan2(y, x).isNaN()) return 0.0
        return wrap360(atan2(y, x) * GlobeProjection.RAD2DEG)
    }

    /** asin 安全包装：输入已 clamp 到 [-1,1]，退化值落赤道 0 不产 NaN。 */
    private fun asinSafe(v: Double): Double =
        if (!v.isFinite()) 0.0 else kotlin.math.asin(v.coerceIn(-1.0, 1.0))

    /** 角度归一到 [0,360)；非有限按 0。 */
    private fun wrap360(deg: Double): Double {
        if (!deg.isFinite()) return 0.0
        var d = deg % 360.0
        if (d < 0.0) d += 360.0
        return d
    }

    /** 经度回绕到 (-180, 180]；非有限按 0。 */
    private fun wrapLng(lng: Double): Double {
        if (!lng.isFinite()) return 0.0
        var l = lng % 360.0
        if (l > 180.0) l -= 360.0
        if (l <= -180.0) l += 360.0
        return l
    }
}

/**
 * 地平弧产物（不可变）。
 *
 * @param points 球面点列（地心笛卡尔 km）；空序列只在视线配置非法 / 姿态全缺时出现
 * @param endpointAzDeg 弧端点方位角（度，正北顺时针）；点列为空记 null
 * @param observerAltM 观测者眼高海拔（米，采样高程 + 身高）
 * @param degraded true = 姿态缺失回填或高程全程缺瓦
 * @param notes 降级备注逐条入列，供上层提示；不静默降级
 */
data class HorizonArc(
    val points: List<GlobeVec3>,
    val endpointAzDeg: Double?,
    val observerAltM: Double,
    val degraded: Boolean,
    val notes: List<String>,
)
