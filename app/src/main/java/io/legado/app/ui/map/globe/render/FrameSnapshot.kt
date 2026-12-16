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
    /**
     * 大气可见性门（纯布尔，不含散射参数）：true = 画外圈辉光壳；false = 整层跳过。
     * 为什么放快照：快照是渲染侧每帧唯一读取的不可变帧描述，渲染门只读本字段，不必再摸开关；
     * 真源在图层开关 [io.legado.app.ui.map.globe.host.MapLayerToggles]，本字段只是每帧投影，不可变、不回写。
     * 谁读：EarthGlobePass 大气辉光壳绘制前的门。
     */
    val atmosVisible: Boolean = true,
    /** 云层可见性门：true = 画云壳环；false = 整层跳过。真源 / 读取口径同 [atmosVisible]。 */
    val cloudVisible: Boolean = true,
    /**
     * 河流水系可见性门：true = 画球面河流折线；false = 整层跳过。
     * 默认 true：与开关默认值一致（F-12 默认开河流）。真源 / 读取口径同 [atmosVisible]。
     */
    val riverVisible: Boolean = true,
    /** 等高线晕渲可见性门：默认 false（专业层，用户显式打开才出现）；口径同 [atmosVisible]。 */
    val contourVisible: Boolean = false,
    /** 卫星底图可见性门：默认 false（专业层；与等高线同属基底互斥组，规则见 core MapLayerContract）；口径同 [atmosVisible]。 */
    val satelliteVisible: Boolean = false,
    val route: GlobeRoute?,
    val routeProgress: Double,
    val markers: List<GlobeMarker>,
    val visibleLabels: List<Pair<GlobePlace, Float>>,
    val powerLayer: PowerLayer,
    val fallbackResolutions: List<OfflineFallback.Resolution>,
    /**
     * 河流水系折线（模型引用，不重算几何）。空 = 兜底无水系：pass 按 [riverVisible] 门
     * 决定是否描线，空表不崩、不留空管。种子缺口见 [SeedRivers] KDoc。
     */
    val rivers: List<GlobeRiver> = emptyList(),
    val sky: SkyFrame? = null,
    /** 道相国学帧状态（N-020）；null = 未入道相，国学图元零残留（冲突 13）。只增字段，既有字段顺序与默认值不动。 */
    val cosmo: CosmoState? = null,
) {

    companion object {

        fun from(scene: GlobeScene): FrameSnapshot {
            // 全量快照：大气 / 云层 / 河流默认都在（字段默认 true），等高线 / 卫星默认关；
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
