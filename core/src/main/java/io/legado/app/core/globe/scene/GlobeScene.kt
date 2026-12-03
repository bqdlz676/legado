package io.legado.app.core.globe.scene

import io.legado.app.core.globe.GlobeVec3
import io.legado.app.core.observer.Observer
import io.legado.app.core.observer.ObserverSource
import io.legado.app.core.terrain.HorizonObservation
import io.legado.app.core.terrain.HorizonSource
import io.legado.app.core.terrain.TerrainSampler

/**
 * 地球仪一体装配内核（纯 JVM，不画图、不读盘、不联网）。
 *
 * ## 定位
 *
 * 一个球把三样东西摆正：地形径向位移网格摘要、六颗卫星球外锚点、第一人称地平弧。三者
 * 共用 [GlobeSpheroid] 同一套半径与单位向量约定，不各立坐标通路。本件只做汇总与缺数据
 * 兜底，渲染 / 着色 / 材质一律不在本层。
 *
 * ## 缺数据口径（验收硬线：不空白）
 *
 * 任何一项缺数据，该项产物记 null 并带可读 [reason]，其余两项照常装配；不抛异常穿透、
 * 不留空白态。缺地形 = 采样器未注入；缺卫星 = 锚点表未注入或条目逐条记 reason；
 * 缺地平 = 弧投影器未注入或视线序列为空。
 *
 * ## 时刻口径
 *
 * [assemble] 的 `atUtcMillis` 透传观测时刻；本层锚点摆高是半径比静态位置，不做过境解算，
 * 时刻相关的卫星位置归 `SatelliteOrbit` / `SatelliteSkyView`；时刻参数保留给后续接线。
 */
class GlobeScene(
    /** 高程采样器；null = 地形项缺数据。 */
    private val sampler: TerrainSampler?,
    /** 卫星锚点表；null = 卫星项缺数据。 */
    private val anchors: SatelliteAnchors?,
    /** 地平弧投影器；null = 地平项缺数据。 */
    private val horizon: HorizonOnGlobe?,
    /** 地形网格摘要边长采样点数（正方形网格边）；默认 5，取 5×5 摘要。 */
    private val gridSteps: Int = DEFAULT_GRID_STEPS,
) {

    companion object {
        /** 地形摘要网格默认边点数：5×5 够出 min/max 与隆起分布，又不抬升采样成本。 */
        const val DEFAULT_GRID_STEPS: Int = 5

        /** 摘要补丁半宽（度）：以观测者为心 ±0.5°，约 ±55km，覆盖近场沙盘隆起。 */
        private const val GRID_PATCH_HALF_DEG: Double = 0.5

        /** 非法网格点数下限：小于 2 退到默认边点数，避免除零 / 空网格。 */
        private const val GRID_STEPS_FLOOR: Int = 2
    }

    /**
     * 一次装配：地表位移网格摘要 + 卫星锚点 + 地平弧。
     *
     * @param observer 观测者快照（位置 / 朝向 / 姿态）
     * @param atUtcMillis 观测时刻 UTC 毫秒戳；本层静态摆高，时刻透传保留
     * @param zoom 地形采样层级；透传给采样器与地平弧
     * @param exaggeration 地形隆起放大系数；0 贴球面，2 双倍隆起
     */
    fun assemble(
        observer: Observer,
        atUtcMillis: Long,
        zoom: Int,
        exaggeration: Double,
    ): Scene {
        val terrain = assembleTerrain(observer, zoom, exaggeration)
        val satellites = assembleSatellites()
        val horizonArc = assembleHorizon(observer, zoom)
        return Scene(
            terrain = terrain,
            satellites = satellites,
            horizon = horizonArc,
            assembledAtUtcMillis = atUtcMillis,
        )
    }

    // ─────────────────────────── 三项装配 ───────────────────────────

    /** 地形摘要：补丁网格逐点采样，出点列、采样点数、最大 / 最小高程；采样器缺失记 null + reason。 */
    private fun assembleTerrain(
        observer: Observer,
        zoom: Int,
        exaggeration: Double,
    ): TerrainScene {
        val safeSampler = sampler
            ?: return TerrainScene(null, 0, null, null, "未注入高程采样器，地形位移网格缺数据")

        val displacement = TerrainDisplacement(safeSampler)
        val steps = gridSteps.coerceAtLeast(GRID_STEPS_FLOOR)
        val points = ArrayList<GlobeVec3>(steps * steps)
        var minElev: Float? = null
        var maxElev: Float? = null

        for (row in 0 until steps) {
            val lat = observer.lat + patchLatDelta(row, steps)
            for (col in 0 until steps) {
                val lng = observer.lng + patchLngDelta(col, steps)
                val elev = displacement.rawElevationM(lng, lat, zoom)
                minElev = if (minElev == null) elev else minOf(minElev, elev)
                maxElev = if (maxElev == null) elev else maxOf(maxElev, elev)
                points += displacement.displacedPoint(lng, lat, zoom, exaggeration)
            }
        }

        return TerrainScene(
            points = points,
            sampleCount = points.size,
            minElevM = minElev,
            maxElevM = maxElev,
            reason = null,
        )
    }

    /** 卫星锚点：逐条解析，可解析出向量 + 半径比，不可解析出 null + 条目原因；整表缺失记整项 reason。 */
    private fun assembleSatellites(): SatelliteScene {
        val table = anchors
            ?: return SatelliteScene(emptyList(), "未注入卫星锚点表，球外摆高缺数据")

        val entries = table.resolveAll().mapIndexed { index, anchor ->
            val id = table.ids().getOrElse(index) { "unknown" }
            if (anchor == null) {
                SatelliteSceneEntry(id, null, null, table.reasonOf(id) ?: "锚点解析失败")
            } else {
                SatelliteSceneEntry(
                    id = anchor.id,
                    point = anchor.point,
                    radiusRatio = anchor.radiusRatio,
                    reason = null,
                )
            }
        }
        return SatelliteScene(entries, reason = null)
    }

    /** 地平弧：观测者快照转地平线观测，投影到球面；投影器缺失或弧点列为空记 null + reason。 */
    private fun assembleHorizon(observer: Observer, zoom: Int): HorizonScene {
        val projector = horizon
            ?: return HorizonScene(null, null, null, "未注入地平弧投影器，地平线弧缺数据")

        val observation = HorizonObservation(
            lat = observer.lat,
            lng = observer.lng,
            altM = observer.altM,
            headingDeg = observer.headingDeg,
            pitchDeg = observer.pitchDeg,
            source = observerSourceToHorizon(observer.source),
        )
        val arc = projector.arc(observation, zoom)

        if (arc.points.isEmpty()) {
            val reason = arc.notes.firstOrNull() ?: "视线序列为空，地平线弧缺数据"
            return HorizonScene(null, null, arc.observerAltM, reason)
        }

        return HorizonScene(
            points = arc.points,
            endpointAzDeg = arc.endpointAzDeg,
            observerAltM = arc.observerAltM,
            reason = null,
        )
    }

    // ─────────────────────────── 内部小工具 ───────────────────────────

    /** 补丁行纬度偏移（度）：从 −半宽到 +半宽均分。 */
    private fun patchLatDelta(row: Int, steps: Int): Double {
        if (steps <= 1) return 0.0
        return -GRID_PATCH_HALF_DEG + 2.0 * GRID_PATCH_HALF_DEG * row / (steps - 1)
    }

    /** 补丁列经度偏移（度）：同纬度均分口径；跨 180° 经线由采样器自身回绕兜底。 */
    private fun patchLngDelta(col: Int, steps: Int): Double {
        if (steps <= 1) return 0.0
        return -GRID_PATCH_HALF_DEG + 2.0 * GRID_PATCH_HALF_DEG * col / (steps - 1)
    }

    /** 观测者来源枚举对齐：两套枚举同三值，逐一映射不丢语义。 */
    private fun observerSourceToHorizon(source: ObserverSource): HorizonSource =
        when (source) {
            ObserverSource.GPS -> HorizonSource.GPS
            ObserverSource.MANUAL -> HorizonSource.MANUAL
            ObserverSource.SENSOR -> HorizonSource.SENSOR
        }
}

/** 地形位移网格摘要产物；[points] 为 null 时整项缺数据，[reason] 给可读原因。 */
data class TerrainScene(
    val points: List<GlobeVec3>?,
    val sampleCount: Int,
    val minElevM: Float?,
    val maxElevM: Float?,
    val reason: String?,
)

/** 单条卫星锚点产物；[point] / [radiusRatio] 为 null 时该条目缺数据，[reason] 给原因。 */
data class SatelliteSceneEntry(
    val id: String,
    val point: GlobeVec3?,
    val radiusRatio: Double?,
    val reason: String?,
)

/** 卫星锚点整项产物；[entries] 逐条可缺，[reason] 非 null 表示整表未注入。 */
data class SatelliteScene(
    val entries: List<SatelliteSceneEntry>,
    val reason: String?,
)

/** 地平弧产物；[points] 为 null 时整项缺数据，[reason] 给可读原因。 */
data class HorizonScene(
    val points: List<GlobeVec3>?,
    val endpointAzDeg: Double?,
    val observerAltM: Double?,
    val reason: String?,
)

/**
 * 一次装配的完整场景快照（不可变）。三项各自独立可缺，互不牵连；
 * [assembledAtUtcMillis] 记录装配时刻，供上层核对时刻口径。
 */
data class Scene(
    val terrain: TerrainScene,
    val satellites: SatelliteScene,
    val horizon: HorizonScene,
    val assembledAtUtcMillis: Long,
)
