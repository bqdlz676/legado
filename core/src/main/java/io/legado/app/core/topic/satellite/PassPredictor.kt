package io.legado.app.core.topic.satellite

import io.legado.app.core.observer.Observer

/**
 * 过境预报内核 · 时间窗内的卫星升起 / 过顶 / 落下（纯 JVM，零平台依赖）。
 *
 * ## 定位
 *
 * 承接 [SatelliteSkyView] 的逐时刻天球投影，在给定 UTC 时间窗内按固定步长采样，
 * 把仰角越过可见阈值（默认 10°）的连续段识别为一次过境：出升起时刻、过顶时刻、
 * 落下时刻、最大仰角、出入口方位角、峰值斜距、持续分钟。本件不渲染、不读系统时钟、
 * 不联网；时间窗与步长一律由调用方传入。
 *
 * ## 口径回源
 *
 * - 阈值与步长：ground_track.json `passThresholds.minElevationDeg=10`、`sampleStepSec=10`、
 *   `minDurationSec=60`；pass_geometry.json `criterion.visibility_rule`。
 * - 采样为离线单周期网格，非实时 TLE 预报；段端点取采样网格上的首末点，端点精度受步长限制。
 *
 * ## 兜底
 *
 * 时间窗非法（终点 ≤ 起点）、步长非正、输入星表为空时返回空表，不抛异常；
 * 单条过境记录的时刻 / 仰角 / 斜距全部来自采样网格，不补造网格外数值。
 */
class PassPredictor(
    private val skyView: SatelliteSkyView,
) {

    companion object {
        /** 默认采样步长（秒），回源 ground_track.json `sampleStepSec`。 */
        const val DEFAULT_STEP_SEC: Long = 10L

        /** 默认最短过境持续（秒），回源 ground_track.json `minDurationSec`。 */
        const val DEFAULT_MIN_DURATION_SEC: Double = 60.0

        /**
         * 样例条目装配工厂（新增兜底入口，[GeometrySample] 构造器签名不变）：接收接线层
         * 解析出的可空字段。
         *
         * 兜底口径：
         * - max_elev_deg / window_min / range_km 为必需对照量，任一 null →
         *   [GeometrySampleResult.Missing]，reason 按次序点名首个缺失字段；适用条件：
         *   pass_geometry.json 条目缺键 / 键值非数值。
         * - entry_az_deg / exit_az_deg / azimuth_sweep_deg 为可选方位量，缺失按既定默认 0.0；
         *   0.0 仅表示"样例未给该方位量"，不代表真实出入口方位，方位断言不得用该默认值。
         */
        fun sampleFromCatalog(
            satId: String,
            maxElevDeg: Double?,
            windowMin: Double?,
            rangeKm: Double?,
            entryAzDeg: Double? = null,
            exitAzDeg: Double? = null,
            azimuthSweepDeg: Double? = null,
        ): GeometrySampleResult {
            // 逐字段直检兜底：首个缺失的必需对照量即落 Missing；不用 !! 断言，缺件路径不抛异常。
            val maxElev = maxElevDeg ?: return GeometrySampleResult.Missing("样例字段 max_elev_deg 缺失或非数值")
            val window = windowMin ?: return GeometrySampleResult.Missing("样例字段 window_min 缺失或非数值")
            val range = rangeKm ?: return GeometrySampleResult.Missing("样例字段 range_km 缺失或非数值")
            return GeometrySampleResult.Complete(
                GeometrySample(
                    satId = satId,
                    maxElevDeg = maxElev,
                    windowMin = window,
                    rangeKm = range,
                    entryAzDeg = entryAzDeg ?: 0.0,
                    exitAzDeg = exitAzDeg ?: 0.0,
                    azimuthSweepDeg = azimuthSweepDeg ?: 0.0,
                ),
            )
        }
    }

    /**
     * 一次过境事件。
     *
     * @param satelliteId 卫星 id（对齐 satellites.json `id`）
     * @param riseUtcMillis 仰角首入阈值的采样时刻
     * @param culminationUtcMillis 段内最大仰角时刻
     * @param setUtcMillis 仰角末出阈值的采样时刻
     * @param maxElevationDeg 段内最大仰角 deg
     * @param entryAzDeg 升起方位角 deg（正北顺时针）
     * @param exitAzDeg 落下方位角 deg
     * @param peakRangeKm 过顶时刻斜距 km
     * @param durationMin 过境持续分钟（末点 − 起点）/ 60000
     */
    data class PassEvent(
        val satelliteId: String,
        val riseUtcMillis: Long,
        val culminationUtcMillis: Long,
        val setUtcMillis: Long,
        val maxElevationDeg: Double,
        val entryAzDeg: Double,
        val exitAzDeg: Double,
        val peakRangeKm: Double,
        val durationMin: Double,
    )

    /**
     * pass_geometry.json 样例对照条目：离线几何参考值，供集成测做容差断言。
     *
     * @param satId 卫星 id
     * @param maxElevDeg 样例最大仰角 deg
     * @param windowMin 样例过境持续分钟
     * @param rangeKm 样例峰值斜距 km
     * @param entryAzDeg 样例入口方位 deg；@param exitAzDeg 样例出口方位 deg
     * @param azimuthSweepDeg 样例方位扫过角 deg
     */
    data class GeometrySample(
        val satId: String,
        val maxElevDeg: Double,
        val windowMin: Double,
        val rangeKm: Double,
        val entryAzDeg: Double,
        val exitAzDeg: Double,
        val azimuthSweepDeg: Double,
    )

    /**
     * 时间窗内逐星扫过境。
     *
     * @param observer 观测者快照
     * @param startUtcMillis 窗起点 UTC 毫秒
     * @param endUtcMillis 窗终点 UTC 毫秒
     * @param stepSec 采样步长秒；≤0 回落 [DEFAULT_STEP_SEC]
     * @param minElevationDeg 可见仰角阈值 deg；默认 10°
     * @param minDurationSec 最短过境持续秒；短于该值的段丢弃（对齐 visibilityCriterion）
     * @return 过境事件表；窗内无过镜返回空表
     */
    fun predict(
        observer: Observer,
        startUtcMillis: Long,
        endUtcMillis: Long,
        stepSec: Long = DEFAULT_STEP_SEC,
        minElevationDeg: Double = SatelliteSkyView.DEFAULT_MIN_ELEVATION_DEG,
        minDurationSec: Double = DEFAULT_MIN_DURATION_SEC,
    ): List<PassEvent> {
        if (endUtcMillis <= startUtcMillis) return emptyList()
        val stepMillis = if (stepSec > 0L) stepSec * 1000L else DEFAULT_STEP_SEC * 1000L

        // 逐时刻投影，缓存每颗星的仰角 / 方位 / 斜距 / 可见结论序列。
        val series = LinkedHashMap<String, MutableList<Sample>>()
        var t = startUtcMillis
        while (t <= endUtcMillis) {
            val snapshot = skyView.project(observer, t)
            for (sat in snapshot.satellites) {
                val list = series.getOrPut(sat.id) { mutableListOf() }
                list.add(Sample(t, sat.elevationDeg, sat.azimuthDeg, sat.rangeKm, sat.visible))
            }
            t += stepMillis
        }

        return series.flatMap { (satId, samples) ->
            collectSegments(satId, samples, minElevationDeg, minDurationSec)
        }
    }

    /** 单星序列内的连续过阈段 → 过境事件；短于最短持续的段丢弃。 */
    private fun collectSegments(
        satId: String,
        samples: List<Sample>,
        minElevationDeg: Double,
        minDurationSec: Double,
    ): List<PassEvent> {
        val events = mutableListOf<PassEvent>()
        var i = 0
        while (i < samples.size) {
            if (!samples[i].visible) {
                i += 1
                continue
            }
            var j = i
            while (j < samples.size && samples[j].visible) j += 1
            val segment = samples.subList(i, j)
            val peak = segment.maxByOrNull { it.elDeg } ?: segment.first()
            val rise = segment.first()
            val set = segment.last()
            val durationMin = (set.timeMillis - rise.timeMillis) / 60_000.0
            if (durationMin * 60.0 >= minDurationSec) {
                events.add(
                    PassEvent(
                        satelliteId = satId,
                        riseUtcMillis = rise.timeMillis,
                        culminationUtcMillis = peak.timeMillis,
                        setUtcMillis = set.timeMillis,
                        maxElevationDeg = peak.elDeg,
                        entryAzDeg = rise.azDeg,
                        exitAzDeg = set.azDeg,
                        peakRangeKm = peak.rangeKm,
                        durationMin = durationMin,
                    ),
                )
            }
            i = j
        }
        return events
    }

    /** 采样网格上的单点缓存。 */
    private data class Sample(
        val timeMillis: Long,
        val elDeg: Double,
        val azDeg: Double,
        val rangeKm: Double,
        val visible: Boolean,
    )
}

/**
 * 几何样例条目装配结论 sealed：必需字段齐全给 [Complete]；缺失给 [Missing]。
 * 纯函数——不读盘、不解析 JSON；字段值由接线层解析后以可空参数传入，缺件分支供
 * 测试显式断言，不再 assumeNotNull 跳过。
 */
sealed class GeometrySampleResult {
    /** 样例齐全：可与过境事件做容差对照。 */
    data class Complete(val sample: PassPredictor.GeometrySample) : GeometrySampleResult()

    /** 缺件：必需对照量缺失；[reason] 点名首个缺失字段。 */
    data class Missing(val reason: String) : GeometrySampleResult()
}
