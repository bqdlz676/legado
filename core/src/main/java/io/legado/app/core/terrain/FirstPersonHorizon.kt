package io.legado.app.core.terrain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** 观测者来源：定位 / 手工录入 / 姿态传感器；与 observer 包四投影口径对齐。 */
enum class HorizonSource {
    /** 卫星定位。 */
    GPS,

    /** 手工拖动 / 手工录入（缺传感器降级后的落位）。 */
    MANUAL,

    /** 罗盘 / 陀螺仪等姿态传感器。 */
    SENSOR,
}

/**
 * 第一人称观测者快照（不可变）。
 * @param lat 纬度（度，北正南负）
 * @param lng 经度（度，东经正西经负）
 * @param altM 海拔（米）；采样时由「高程采样 + 身高」覆盖，入参仅作兜底
 * @param headingDeg 朝向角（度，[0,360)，正北顺时针）
 * @param pitchDeg 俯仰角（度，[-90,90]，上仰正）
 * @param source 定位 / 姿态来源
 */
data class HorizonObservation(
    val lat: Double,
    val lng: Double,
    val altM: Double,
    val headingDeg: Double,
    val pitchDeg: Double,
    val source: HorizonSource,
)

/**
 * 视线方向单点地平线采样结果（不可变）。
 * @param rangeKm 距观测者大圆距离（km）
 * @param azDeg 视线方位角（度，正北顺时针）
 * @param terrainElevM 该点地形高程（米，来自 [TerrainSampler]）
 * @param sightElDeg 视线高度角（度；相对观测者眼高的直线仰角，上正下负）
 * @param blocked true = 地形高于观测者眼高，该方向被地面 / 山体遮蔽
 */
data class HorizonSample(
    val rangeKm: Double,
    val azDeg: Double,
    val terrainElevM: Float,
    val sightElDeg: Double,
    val blocked: Boolean,
)

/**
 * 地平线扫描结果（不可变）。
 * @param samples 沿视线按距离步进取样的序列；空序列只在步长 / 量程配置非法时出现
 * @param degraded true = 姿态缺失按 manual 回填，或高程采样全程缺瓦
 * @param notes 降级备注（可读原因逐条入列，供上层提示；不静默降级）
 */
data class HorizonResult(
    val samples: List<HorizonSample>,
    val degraded: Boolean,
    val notes: List<String>,
)

/**
 * 第一人称地平线内核：给定观测者位置与朝向，沿视线按距离步进取样地形高程，
 * 输出逐点视线仰角与遮蔽判定。纯 JVM 纯函数，不读传感器、不读时钟、不绘图。
 *
 * 接线口径（验收硬线②）：地形高程全部走注入的 [TerrainSampler.elevationAt]，
 * 与 2D 晕渲 / 3D 隆起 / 球面位移同一份高程服务，本件不另建读数通路。
 *
 * 降级口径：无传感器（heading / pitch 非有限）时按 manual 回填 0 朝向 0 俯仰，
 * 来源改 MANUAL，结果标 [HorizonResult.degraded]；缺瓦由采样器返回 0f，本件不崩、不留空白态。
 */
class FirstPersonHorizon(
    private val sampler: TerrainSampler,
    /** 观测者眼高（米）：站立视高默认 1.7，叠加在采样高程之上。 */
    private val eyeHeightM: Double = DEFAULT_EYE_HEIGHT_M,
    /** 视线取样步长（km）：默认 1km，过密抬升剖面成本，过疏漏掉近距陡坎。 */
    private val stepKm: Double = DEFAULT_STEP_KM,
    /** 视线最大量程（km）：默认 30km，超出不再取样；曲率遮蔽归上层几何判定。 */
    private val maxRangeKm: Double = DEFAULT_RANGE_KM,
) {

    companion object {
        /** 默认眼高（米）：成人站立视高 1.7m。 */
        const val DEFAULT_EYE_HEIGHT_M: Double = 1.7

        /** 默认取样步长（km）。 */
        const val DEFAULT_STEP_KM: Double = 1.0

        /** 默认最大量程（km）。 */
        const val DEFAULT_RANGE_KM: Double = 30.0

        /** 地球半径（km）：对齐 GlobeProjection.EARTH_RADIUS_KM=6371。 */
        private const val EARTH_RADIUS_KM: Double = 6371.0

        /** 角度 ↔ 弧度；非常量表达式，companion 内普通 val 即可。 */
        private val DEG2RAD: Double = Math.PI / 180.0
        private val RAD2DEG: Double = 180.0 / Math.PI

        /** 遮蔽判定容差（米）：眼高附近小幅起伏不判遮蔽，避免平地抖动出 blocked。 */
        const val BLOCK_EPS_M: Double = 0.5
    }

    /**
     * 扫描入口：观测者 + 朝向 → 视线方向逐点地平线序列。
     * @param observation 观测者快照；姿态非法走 manual 降级
     * @param zoom 高程采样层级；透传给 [TerrainSampler]
     */
    fun scan(observation: HorizonObservation, zoom: Int): HorizonResult {
        val notes = ArrayList<String>()
        var degraded = false

        // 姿态降级：朝向 / 俯仰非有限（缺罗盘 / 陀螺仪）→ manual 回填 0，来源改 MANUAL。
        var heading = observation.headingDeg
        var pitch = observation.pitchDeg
        if (!heading.isFinite() || !pitch.isFinite()) {
            notes += "朝向 / 俯仰非有限（缺传感器），按 manual 回填 heading=0、pitch=0"
            heading = 0.0
            pitch = 0.0
            degraded = true
        }
        val headingNorm = wrap360(heading)
        val pitchNorm = pitch.coerceIn(-90.0, 90.0)

        // 观测者眼高海拔：采样高程 + 眼高；采样缺瓦回 0f 时眼高仍保留。
        val groundAlt = sampler.elevationAt(observation.lng, observation.lat, zoom)
        val observerAltM = groundAlt + eyeHeightM

        val step = if (stepKm.isFinite() && stepKm > 0.0) stepKm else DEFAULT_STEP_KM
        val rangeMax = if (maxRangeKm.isFinite() && maxRangeKm > 0.0) maxRangeKm else DEFAULT_RANGE_KM
        if (step >= rangeMax) {
            notes += "步长 ≥ 量程，视线序列为空；配置归上层校正"
            return HorizonResult(emptyList(), degraded = true, notes = notes)
        }

        val samples = ArrayList<HorizonSample>()
        var range = step
        while (range <= rangeMax) {
            val point = destination(observation.lat, observation.lng, headingNorm, range)
            val terrainElev = sampler.elevationAt(point.lng, point.lat, zoom)
            val rangeM = range * 1000.0
            val sightEl = if (rangeM > 0.0) {
                atan2((terrainElev - observerAltM).toDouble(), rangeM) * RAD2DEG
            } else 0.0
            // 遮蔽判定：地形高于观测者眼高即被挡；俯仰角只作设备相对角，不参与世界遮蔽。
            val blocked = terrainElev > observerAltM + BLOCK_EPS_M
            samples += HorizonSample(
                rangeKm = range,
                azDeg = headingNorm,
                terrainElevM = terrainElev,
                sightElDeg = (sightEl - pitchNorm).coerceIn(-90.0, 90.0),
                blocked = blocked,
            )
            range += step
        }
        if (samples.isEmpty()) degraded = true
        return HorizonResult(samples, degraded, notes)
    }

    // ─────────────────────────── 内部球面几何 ───────────────────────────

    /** 球面 destination 公式：起点 + 方位角 + 大圆距离 → 终点经纬（对齐 observer.GeoMath）。 */
    private fun destination(lat: Double, lng: Double, azDeg: Double, rangeKm: Double): TerrainLatLng {
        val φ1 = lat.coerceIn(-90.0, 90.0) * DEG2RAD
        val λ1 = lng * DEG2RAD
        val θ = wrap360(azDeg) * DEG2RAD
        val δ = (rangeKm / EARTH_RADIUS_KM).coerceAtLeast(0.0)
        val φ2 = asinSafe(
            (sin(φ1) * cos(δ) + cos(φ1) * sin(δ) * cos(θ)).coerceIn(-1.0, 1.0),
        )
        val λ2 = λ1 + atan2(
            sin(θ) * sin(δ) * cos(φ1),
            cos(δ) - sin(φ1) * sin(φ2),
        )
        return TerrainLatLng(
            lat = φ2 * RAD2DEG,
            lng = wrapLng(λ2 * RAD2DEG),
        )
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
