package io.legado.app.ui.map.globe.data

import io.legado.app.ui.map.globe.replay.route.GlobeRiver

/**
 * 内置种子河流水系（纯 JVM，离线兜底）。
 *
 * 现状缺口：球面水系事实坐标尚未灌入。模型 [GlobeRiver] 与球面弧采样已就绪，
 * 公开水系矢量（Natural Earth / 水系管线坐标）由独立数据管道补齐；本兜底包不凭
 * 记忆编坐标，空表时河流层一行不画，不崩、不留空管。
 *
 * 最小数据面：每条河流 = `id` / `name` / `pts`（[纬度, 经度] 折线控制点 ≥2）/ `width`；
 * 灌入后 [FrameSnapshot.from] 自动带上，地球 pass 按 `layerOn(MapLayer.RIVER)` 位门描线，无需改渲染。
 */
object SeedRivers {

    val all: List<GlobeRiver> = emptyList()
}
