package io.legado.app.core.topic.satellite

import io.legado.app.core.observer.Observer
import io.legado.app.core.observer.ObserverFallback

/**
 * 手机第一人称天球 · 卫星投影内核（D-15 观测者接线 · 专题天球段）。
 *
 * ## 定位
 *
 * 把一组卫星轨道解算器在给定时刻投影到「观测者第一人称天球」：每颗星出方位角 /
 * 高度角 / 斜距 / 可见性。观测者快照复用 `core/observer/ObserverProjection.kt` 的
 * 公开模型 `Observer` 与无传感器兜底 `ObserverFallback`，不改观测者内核签名；
 * 轨道几何复用 `SatelliteOrbit`，本件只做汇总、可见性阈值判定与设备相对角折算。
 *
 * ## 可见性口径（回源 pass_geometry.json / ground_track.json passThresholds）
 *
 * - 仰角 el ≥ [DEFAULT_MIN_ELEVATION_DEG]（10°）判可见；低于阈值仍照常出记录，
 *   仰角可为负（地平线以下），**不返 null、不留空白态**。
 * - 地形遮蔽 / 大气折射不在本件判定（高程场未接线，见 observer_runtime.terrainOcclusion）。
 *
 * ## 确定性
 *
 * 纯函数：同一观测者、同一时刻两次投影逐字段相等；无随机、不读系统时钟、不联网。
 */
class SatelliteSkyView(
    private val entries: List<SkyEntry>,
    /** 可见性仰角阈值 deg；回源 pass_geometry.json `criterion.min_elevation_deg`。 */
    private val minElevationDeg: Double = DEFAULT_MIN_ELEVATION_DEG,
) {

    companion object {
        /** 默认可见仰角阈值 10°（与 pass_geometry.json / ground_track.json 同口径）。 */
        const val DEFAULT_MIN_ELEVATION_DEG: Double = 10.0
    }

    /**
     * 投影条目：卫星身份 + 其轨道解算器。由接线层从 satellites.json 装载后注入；
     * core 不读盘、不解析 JSON。
     */
    data class SkyEntry(
        val id: String,
        val name: String,
        val orbit: SatelliteOrbit,
    )

    /**
     * 单星天球记录。[visible] 为仰角过阈值结论；[aboveHorizon] 为是否在地平线以上，
     * 两者口径不同：前者是过境可见判据，后者只是几何上下方。
     *
     * @param deviceAzDeg 相对手机朝向的方位角（az − heading，0–360）；缺传感器降级后等同世界 az
     * @param deviceElDeg 相对手机俯仰的高度角（el − pitch，-90 ~ 90）
     */
    data class SkySatellite(
        val id: String,
        val name: String,
        val azimuthDeg: Double,
        val elevationDeg: Double,
        val rangeKm: Double,
        val visible: Boolean,
        val aboveHorizon: Boolean,
        val deviceAzDeg: Double,
        val deviceElDeg: Double,
    )

    /** 某一时刻的天球快照：归一后的观测者 + 时刻 + 全量卫星记录（不可见星也在表内）。 */
    data class SkySnapshot(
        val observer: Observer,
        val atUtcMillis: Long,
        val satellites: List<SkySatellite>,
    )

    /**
     * 正向投影：观测者 + 时刻 → 天球快照。
     *
     * 观测者先过 `ObserverFallback.noSensorFallback` 归一：姿态非有限时回填 manual
     * 姿态，保证四套投影与本件都可调用；投影结果同时给世界地平坐标与设备相对角。
     * 输入条目表为空时返回空卫星表兜底（无星可投），但单条记录字段永不缺省。
     */
    fun project(observer: Observer, atUtcMillis: Long): SkySnapshot {
        val safeObserver = ObserverFallback.noSensorFallback(observer).observer
        val records = entries.map { entry ->
            val azAlt = entry.orbit.altAz(safeObserver, atUtcMillis)
            // 通道闸（回源 ground_track.json visibilityCriterion）：观测者纬度绝对值大于轨道
            // 倾角时，星下点纬度到不了观测者纬度，全天无过顶通道，该星对本观测者不可见。
            val channelOpen = Math.abs(safeObserver.lat) <= Math.abs(entry.orbit.elements.iDeg)
            val visible = channelOpen && azAlt.elDeg >= minElevationDeg
            val deviceAz = wrap360(azAlt.azDeg - safeObserver.headingDeg)
            val deviceEl = (azAlt.elDeg - safeObserver.pitchDeg).coerceIn(-90.0, 90.0)
            SkySatellite(
                id = entry.id,
                name = entry.name,
                azimuthDeg = azAlt.azDeg,
                elevationDeg = azAlt.elDeg,
                rangeKm = azAlt.rangeKm,
                visible = visible,
                aboveHorizon = azAlt.aboveHorizon,
                deviceAzDeg = deviceAz,
                deviceElDeg = deviceEl,
            )
        }
        return SkySnapshot(safeObserver, atUtcMillis, records)
    }

    /** 条目数（供上层核对装载是否齐全）。 */
    fun entryCount(): Int = entries.size

    /** 可见性判定：仰角 ≥ 阈值即可见；边界 10.0° 计入可见（闭区间）。 */
    fun isVisible(elDeg: Double): Boolean = elDeg >= minElevationDeg

    private fun wrap360(deg: Double): Double {
        if (!deg.isFinite()) return 0.0
        var d = deg % 360.0
        if (d < 0.0) d += 360.0
        return d
    }
}
