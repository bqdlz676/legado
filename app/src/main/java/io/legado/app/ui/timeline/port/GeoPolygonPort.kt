package io.legado.app.ui.timeline.port

/**
 * FU-246 根据地多边形端口（乙组 W8 · 战役 / 推演依赖接缝）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-246。
 *
 * 口径：
 * - 按地名（根据地 / 据点）取边界多边形；史料缺数据时返回 null。
 * - 返回 null 由宿主画虚线并标注“史料缺口”，端口不得自造补点或跨缺口连线。
 *
 * 边界：端口只提供查询面，不持 View、不做 IO；真实数据由装配层注入实现件，
 * 本包不造演示多边形。供 `LongMarchHost` 一侧的 `MarchGeoBridge` 后续替换。
 */

/** 地理坐标点：[lat] 纬度、[lon] 经度（十进制度，WGS-84 口径）。 */
data class GeoPoint(val lat: Double, val lon: Double)

/**
 * 闭合边界多边形。
 *
 * @property points 顶点序列，顺序即边界走向；空表表示无可用顶点（缺口态）。
 * @property closed 首尾是否应按闭合环处理；false 表示开放折线，由宿主按缺口口径出图。
 */
data class Polygon(val points: List<GeoPoint>, val closed: Boolean)

/** 根据地多边形查询端口。 */
interface GeoPolygonPort {
    /**
     * 按地名取边界多边形。
     *
     * @param name 根据地 / 据点名。
     * @return 命中的多边形；史料缺数据返回 null，宿主据此画虚线标注“史料缺口”。
     */
    fun polygonOf(name: String): Polygon?
}
