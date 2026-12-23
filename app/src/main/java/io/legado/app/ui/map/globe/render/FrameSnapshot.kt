package io.legado.app.ui.map.globe.render

import io.legado.app.ui.map.globe.data.SeedAtlas
import io.legado.app.ui.map.globe.data.SeedRivers
import io.legado.app.ui.map.globe.astro.contract.SkyFrame
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.math.Vec3
import io.legado.app.ui.map.globe.mesh.LodLevel
import io.legado.app.ui.map.globe.offline.DegradationLevel
import io.legado.app.ui.map.globe.offline.FallbackDomain
import io.legado.app.ui.map.globe.offline.OfflineFallback
import io.legado.app.ui.map.globe.replay.marker.GlobeMarker
import io.legado.app.ui.map.globe.replay.marker.GlobePlace
import io.legado.app.ui.map.globe.replay.power.PowerLayer
import io.legado.app.ui.map.globe.replay.route.GlobeRiver
import io.legado.app.ui.map.globe.replay.route.GlobeRoute
import io.legado.app.ui.map.globe.terrain.GlobeContour
import io.legado.app.ui.map.globe.scene.AtmosphereSpec
import io.legado.app.ui.map.globe.scene.CloudSpec
import io.legado.app.ui.map.globe.scene.GlobeScene
import io.legado.app.ui.map.globe.scene.LabelScheme
import io.legado.app.ui.map.globe.scene.OceanSpec

/**
 * 一帧的不可视描述快照（纯 JVM）。
 *
 * 渲染层每帧从 [GlobeScene] 拍一份快照，按快照组织 pass；快照不可变，
 * 避免绘制过程中场景状态被手势 / 回放线程改写造成一帧内前后不一致。
 *
 * 离线兜底：[degradation] 决定走真实纹理还是程序化 / 种子；任何档位都带齐
 * 路线、光针、标签、势力的兜底数据，不出现空白 pass。
 *
 * 性能：势力贴球壳色块（128×128 采样）不在快照装配时重算，只把 [powerLayer]
 * 引用交给渲染层，由渲染层按 LOD 缓存色块，避免每帧射线法扫全网格。
 */
data class FrameSnapshot(
    val lod: LodLevel,
    val cameraDistance: Float,
    val distanceRatio: Float,
    val sunDir: Vec3,
    val cloudRotationDeg: Double,
    val degradation: DegradationLevel,
    /** 星空域独立档位：只由 SKY 种类集合算档，不被地球域缺档拉低（§十三.8）。 */
    val skyDegradation: DegradationLevel,
    val atmosphere: AtmosphereSpec,
    val clouds: CloudSpec,
    val ocean: OceanSpec,
    val route: GlobeRoute?,
    val routeProgress: Double,
    val markers: List<GlobeMarker>,
    val visibleLabels: List<Pair<GlobePlace, Float>>,
    val powerLayer: PowerLayer,
    val fallbackResolutions: List<OfflineFallback.Resolution>,
    /**
     * 图层开关位掩码：第 i 位对应 MapLayer.entries[i].ordinal（1 = 开，0 = 关）。
     * 快照不可变，开关在 [io.legado.app.ui.map.globe.host.MapLayerToggles.apply] 收口写入；
     * 渲染层逐位判定，关闭的层整段跳过绘制（零 draw call，不画透明填充）。
     */
    val layerMask: Int = ALL_LAYERS_ON,
    /**
     * 河流水系折线（模型引用，不重算几何）。空 = 兜底无水系：pass 按
     * [io.legado.app.ui.map.globe.host.MapLayer] 的 RIVER 位决定是否描线，
     * 空表不崩、不留空管。种子缺口见 [SeedRivers] KDoc。
     */
    val rivers: List<GlobeRiver> = emptyList(),
    /**
     * 等高线兜底列表。兜底源：无 SRTM 高程 PNG 时由 TerrainSource 程序化高程派生，当前装配
     * 先置空（见 [GlobeContour] 注释）。插口：高程 PNG / 等值线矢量就位后注入本字段。
     */
    val contours: List<GlobeContour> = emptyList(),
    val sky: SkyFrame? = null,
    /** 道相国学帧状态（N-020）；null = 未入道相，国学图元零残留（冲突 13）。只增字段，既有字段顺序与默认值不动。 */
    val cosmo: CosmoState? = null,
) {

    companion object {

        /** 八层全开的掩码初值（-1 = 全 1 位）；未经过开关收口的快照（如测试直构）按全开处理，不丢既有图元。 */
        const val ALL_LAYERS_ON: Int = -1

        fun from(scene: GlobeScene): FrameSnapshot {
            // 全量快照：大气 / 云层 / 河流默认都在（掩码全开），等高线 / 卫星默认关；
            // 开关投影由图层开关 apply 改写，本处不判开关。
            val replay = scene.replay
            val route = replay.route()
            val resolutions = scene.fallback.resolveAll()
            val labels = LabelScheme.visible(SeedAtlas.places, scene.distanceRatio.toDouble())

            return FrameSnapshot(
                lod = scene.currentLod,
                cameraDistance = scene.cameraDistance,
                distanceRatio = scene.distanceRatio,
                sunDir = scene.sunDir,
                cloudRotationDeg = scene.cloudRotationDeg,
                degradation = scene.fallback.degradation(FallbackDomain.EARTH),
                skyDegradation = scene.fallback.degradation(FallbackDomain.SKY),
                atmosphere = scene.atmosphere,
                clouds = scene.clouds,
                ocean = scene.ocean,
                route = route,
                routeProgress = replay.routeProgress(),
                markers = replay.markers(),
                visibleLabels = labels,
                powerLayer = replay.powers,
                fallbackResolutions = resolutions,
                rivers = SeedRivers.all,
                sky = scene.sky,
            )
        }
    }
}
