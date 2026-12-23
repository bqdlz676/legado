package io.legado.app.core.relativity.sky

/**
 * 第一人称天球纯 JVM 数据模型（相对论专题 · R4 地面模式）。
 *
 * ## 定位
 *
 * 承接 R1 冻结数据包：`topics/relativity/observer_runtime.json`（天球投影口径 / 拖拽映射 /
 * 初始姿态 / 默认观测点）、`ground_track.json`（星下点轨迹 / 过境窗口 / 阈值 / 时效口径）、
 * `satellites.json`（卫星名 / 根数 epoch / 轨道高度 / 周期）。本件只承载解析后 DTO，不读盘、
 * 不解析 JSON、不碰 Android / Compose 类型；JSON 解析归 app 侧适配器（可碰 gson）。
 *
 * ## 数值红线（与 R2 交接单第三节口径一致）
 *
 * - 轨道位置一律取 `subsats` 预采样星下点，本层不按 Kepler 根数另推一套星历；
 * - 展示层只做地平投影（az/el/斜距）与姿态换算，不重算轨道、不伪装精密定轨；
 * - 观测时刻由调用方传入 utcMillis，本件不取系统钟；缺数据走兜底 DTO，不出空白态。
 */

/**
 * 天球投影与交互口径（对应 observer_runtime.json 的 `skyProjection` / `dragToAzEl` /
 * `initialAttitude` / `defaultObserver` / `constants` 块）。
 *
 * @param projection 投影名，口径固定 `spherical_altaz`（地平方位-高度投影）。
 * @param fovDeg 水平视场角（度），数据包默认 60；展示层按此把相对方位折到屏幕横向。
 * @param upAxis 屏幕上轴口径，固定 `phoneY`（手机竖直 Y 轴为天球上方向）。
 * @param sensorRequired 姿态传感器清单（`compass` / `gyro`）；缺件时走触屏拖动兜底。
 * @param fallbackNote 无传感器兜底说明文案（数据包原文，展示层只读不改写）。
 * @param initialAzDeg 初始镜头方位角（正北 0° 顺时针），缺传感器时即拖动起点。
 * @param initialElDeg 初始镜头高度角（-90~90），缺传感器时即拖动起点。
 * @param azPerScreenWidthDeg 整屏宽横向拖动对应的方位角增量（度）；运行期按真实视口宽折算每像素度数。
 * @param elPerScreenHeightDeg 整屏高纵向拖动对应的高度角增量（度）；运行期按真实视口高折算。
 * @param azWrapDeg 方位角循环圈度，固定 360。
 * @param elClampMin 高度角下限，-90。
 * @param elClampMax 高度角上限，90。
 * @param defaultLat 无定位兜底纬度（赤道原点演示点，不代表真实位置）。
 * @param defaultLng 无定位兜底经度。
 * @param defaultAltM 无定位兜底海拔（米），海平面 0。
 * @param defaultLabel 兜底观测点说明文案。
 * @param earthRadiusKm 地球半径（km），取 observer_runtime.constants.R_EQUATOR_KM，球面几何口径。
 */
data class RelativitySkyConfig(
    val projection: String,
    val fovDeg: Double,
    val upAxis: String,
    val sensorRequired: List<String>,
    val fallbackNote: String,
    val initialAzDeg: Double,
    val initialElDeg: Double,
    val azPerScreenWidthDeg: Double,
    val elPerScreenHeightDeg: Double,
    val azWrapDeg: Double,
    val elClampMin: Double,
    val elClampMax: Double,
    val defaultLat: Double,
    val defaultLng: Double,
    val defaultAltM: Double,
    val defaultLabel: String,
    val earthRadiusKm: Double,
)

/**
 * 过境判定阈值（对应 ground_track.json 的 `passThresholds`）。
 *
 * @param minElevationDeg 可见最低仰角（度）；低于此角不计过境可见。
 * @param sampleStepSec 离线采样步长（秒）；窗口起止按该步长网格落位。
 * @param minDurationSec 最短过境持续（秒）；短于此时长的窗口不计入过境。
 */
data class PassThresholds(
    val minElevationDeg: Double,
    val sampleStepSec: Int,
    val minDurationSec: Int,
)

/**
 * 离线根数时效口径（对应 ground_track.json / observer_runtime.json 的 `stalenessPolicy`）。
 *
 * @param okDays 根数龄期 ≤ 该天数：可用（OK）。
 * @param warnDays 根数龄期 > okDays 且 ≤ warnDays：标注 WARN（离线偏旧）；> warnDays 降 LOW。
 */
data class StalenessPolicy(val okDays: Int, val warnDays: Int)

/** 时效档位：可用 / 偏旧告警 / 低置信 / 纪元不可解析。 */
enum class Staleness {
    /** 根数在 okDays 内，可用。 */
    OK,

    /** 根数超 okDays 未超 warnDays，标注偏旧。 */
    WARN,

    /** 根数超 warnDays，置信度降 low；不接实时 TLE 时不得伪装精密定轨。 */
    LOW,

    /** epochISO 缺失 / 不可解析，时效不可判。 */
    UNKNOWN,
}

/** 星下点采样点（对应 ground_track.json `subsats[]` 一项）。 */
data class SubsatPoint(
    val tOffsetSec: Double,
    val lat: Double,
    val lng: Double,
    val unwrapLng: Double,
)

/** 单站过境窗口（对应 windows[stationId][] 一项）。 */
data class PassWindow(
    val startSec: Double,
    val endSec: Double,
    val maxElDeg: Double,
)

/** 自测站点（对应 ground_track.json `selfTestStations[]`）；仅算法对照与窗口归站用。 */
data class SkyStation(
    val id: String,
    val label: String,
    val latDeg: Double,
    val lngDeg: Double,
)

/**
 * 一颗卫星的天球展示数据。
 *
 * @param id 卫星主键（iss / gps / beidou_geo / beidou_igso / galileo / tiangong）。
 * @param name 中文名；@param nameEn 英文名。
 * @param epochISO 根数纪元（ISO-8601 UTC），时效判定用；null 表示数据包未给。
 * @param altitudeKm 轨道高度（km），球面几何地心距用。
 * @param inclinationDeg 轨道倾角（度）；高纬无天顶通道判据由数据包口径承载。
 * @param periodMin 轨道周期（分钟）；过境窗口与周期内归算用。
 * @param footprintRadiusKm 可见性圈地面半径（km），数据包只读值。
 * @param subsats 一个周期内星下点采样（按 tOffsetSec 升序）。
 * @param windows 站点 id → 过境窗口表；未覆盖站点给空表。
 */
data class SkySatellite(
    val id: String,
    val name: String,
    val nameEn: String,
    val epochISO: String?,
    val altitudeKm: Double,
    val inclinationDeg: Double,
    val periodMin: Double,
    val footprintRadiusKm: Double,
    val subsats: List<SubsatPoint>,
    val windows: Map<String, List<PassWindow>>,
)

/** 一帧内单颗卫星的天球落点。 */
data class SkySatPoint(
    val id: String,
    val name: String,
    val nameEn: String,
    /** 世界地平方位角（度，正北顺时针 0–360）。 */
    val azDeg: Double,
    /** 世界地平高度角（度，-90~90）。 */
    val elDeg: Double,
    /** 斜距（km，球面几何）。 */
    val rangeKm: Double,
    /** 相对设备朝向的方位角（az − heading，循环到 0–360）。 */
    val deviceAzDeg: Double,
    /** 相对设备俯仰的高度角（el − pitch，夹 -90~90）。 */
    val deviceElDeg: Double,
    /** 是否达到可见阈值（el ≥ minElevationDeg）。 */
    val visible: Boolean,
    /** 是否落在地平线下（el < 0）。 */
    val belowHorizon: Boolean,
)

/** 单星下一次过境结论；无过境时 [countdownSec] 为 NaN，由展示层落「近期无过境」兜底文案。 */
data class PassInfo(
    val satelliteId: String,
    val stationId: String,
    val stationLabel: String,
    /** 距下一次升起的秒数；无过境 / 无窗口为 NaN。 */
    val countdownSec: Double,
    /** 本周期内窗口起点（秒）；无窗口为 NaN。 */
    val startSec: Double,
    /** 本周期内窗口终点（秒）；无窗口为 NaN。 */
    val endSec: Double,
    /** 窗口内最高仰角（度）。 */
    val maxElDeg: Double,
    /** 当前是否正处于过境窗口内。 */
    val active: Boolean,
)

/** 一帧天球产物：落点 + 过境结论 + 时效档 + 观测者姿态快照。 */
data class SkyFrame(
    val points: List<SkySatPoint>,
    val passes: List<PassInfo>,
    val staleness: Staleness,
    /** 数据包是否整体缺失（解析失败 / 卫星表为空）；true 时展示层落兜底态，不空白。 */
    val missing: Boolean,
    /** 当前姿态是否由罗盘 / 陀螺仪对齐；false = 触屏手动拖动兜底。 */
    val sensorAligned: Boolean,
    /** 归站使用的自测站点 id；无匹配站点为 null。 */
    val stationId: String?,
)
