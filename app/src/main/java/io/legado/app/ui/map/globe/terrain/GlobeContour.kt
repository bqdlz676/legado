package io.legado.app.ui.map.globe.terrain

import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.math.Vec3

/**
 * 球面等高线（纯 JVM，切片 17 / 19）。
 *
 * 数据口径：
 *  - 真实源插口：SRTM30 全球高程 PNG（TextureKind.ELEVATION）就位后，按高程带在球面
 *    网格上跑等值线（marching squares）产出本类型折线；历史疆界 / 地形矢量另走 GeoJSON。
 *  - 兜底源：无高程 PNG 时由 [TerrainSource] 的程序化 fbm 高程兜底；当前装配层先置空列表，
 *    等高线 pass 见空即跳过，不画透明线、不留空管（与河流 SEED_VECTOR_NONE 同一兜底口径）。
 *
 * @param id 等值线稳定 id（高程带序号 + 环序号），单测 / 重绘去重用
 * @param levelMeters 该线高程（米）；与 GlobeConfig.SNOWLINE_METERS 等阈值同口径
 * @param pts 经纬度折线控制点：[纬度, 经度]，公开地形事实坐标
 */
data class GlobeContour(
    val id: String,
    val levelMeters: Double,
    val pts: List<Pair<Double, Double>>,
) {

    fun isValid(): Boolean = pts.size >= 2

    /** 折线控制点 → 球面单位方向；投影层直接消费，不在本类重复大圆插值。 */
    fun directions(): List<Vec3> =
        pts.map { (lat, lng) -> Geo.direction(lat, lng) }
}
