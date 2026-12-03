package io.legado.app.core.globe.scene

import io.legado.app.core.observer.Observer
import io.legado.app.core.terrain.TerrainSampler

/**
 * 地球仪场景内核入口（接线自证件）。
 *
 * ## 定位
 *
 * `GlobeScene.assemble` 经本入口被内核调用，堵住「写完没人调＝死链路」事故七类缺口：
 * 场景装配不允许只定义不接线。app 接线层未来从这里取场景快照；core 内单测也从本入口
 * 进入，保证装配链路上没有悬空件。
 *
 * ## 职责边界
 *
 * 本件只做端口收拢与委托：采样器 / 锚点表 / 弧投影器由接线层注入（可空，缺数据由
 * [GlobeScene] 逐项记 null + reason），本件不读盘、不解析 JSON、不持平台上下文。
 */
object GlobeEntry {

    /**
     * 装配入口：观测者 + 时刻 + 层级 + 隆起系数 → 完整场景快照。
     *
     * 委托 [GlobeScene.assemble]；四个端口均可传 null，对应三项缺数据兜底，不抛穿透。
     */
    fun assembleScene(
        observer: Observer,
        atUtcMillis: Long,
        zoom: Int,
        exaggeration: Double,
        sampler: TerrainSampler?,
        anchors: SatelliteAnchors?,
        horizon: HorizonOnGlobe?,
    ): Scene = GlobeScene(sampler, anchors, horizon).assemble(
        observer = observer,
        atUtcMillis = atUtcMillis,
        zoom = zoom,
        exaggeration = exaggeration,
    )

    /** 接线工厂：注入记录表 → 卫星锚点表；记录装载 / JSON 解析归 app 接线层。 */
    fun anchorsOf(records: List<SatelliteAnchors.SatelliteAnchorRecord>): SatelliteAnchors =
        SatelliteAnchors(records)

    /** 接线工厂：采样器 → 地平弧投影器；身高默认 1.7m，可由接线层覆盖。 */
    fun horizonOf(
        sampler: TerrainSampler,
        eyeHeightM: Double = HorizonOnGlobe.DEFAULT_EYE_HEIGHT_M,
    ): HorizonOnGlobe = HorizonOnGlobe(sampler = sampler, eyeHeightM = eyeHeightM)
}
