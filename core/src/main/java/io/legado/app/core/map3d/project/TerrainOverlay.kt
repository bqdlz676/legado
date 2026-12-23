package io.legado.app.core.map3d.project

import io.legado.app.core.map3d.terrain.ElevationField

/**
 * 地形标记（不可变快照）：经纬度 + 展示名；纯数据，不持视图状态。
 *
 * @param lat 纬度（度，[-90, 90]）
 * @param lng 经度（度，(-180, 180]）
 * @param label 标记名（供上层布局取用，本层不解析）
 */
data class TerrainMarker(
    val lat: Double,
    val lng: Double,
    val label: String = "",
)

/**
 * 地形叠加层（纯函数，无状态）：按经纬度把标记投到隆起后的地形上，取该点高度。
 *
 * 映射口径（对齐高度场 u/v 约定）：
 *  - u ∈ [0,1] 西→东，v ∈ [0,1] 北→南；局部平面以场中心为原点：x = u-0.5，z = v-0.5；
 *  - y 轴取高度场采样值（隆起后高程）；
 *  - 边界退化（西≥东、北≤南）或坐标非有限时，平面坐标回落中心 0.0，高度回落场常量。
 */
class TerrainOverlay(private val field: ElevationField) {

    /** 标记 → 隆起地形上的局部三维点；不做屏幕投影，投影交 [ProjectPoint]。 */
    fun terrainPoint(marker: TerrainMarker): Map3dVec3 {
        val height = field.sampleLatLng(marker.lat, marker.lng)

        val u: Double
        val v: Double
        if (!marker.lat.isFinite() || !marker.lng.isFinite() ||
            field.east <= field.west || field.north <= field.south
        ) {
            u = 0.5
            v = 0.5
        } else {
            u = ((marker.lng - field.west) / (field.east - field.west)).coerceIn(0.0, 1.0)
            v = ((field.north - marker.lat) / (field.north - field.south)).coerceIn(0.0, 1.0)
        }
        return Map3dVec3(x = u - 0.5, y = height, z = v - 0.5)
    }
}
