package io.legado.app.ui.map.port

/**
 * FU-233 行迹投影端口（乙-4 全球行迹 D18 接缝，纯 JVM、零平台依赖）。
 *
 * 为什么需要它：`ui/timeline/TravelTraceHost` 消费 `TracePoint(label, lat, lon, year)`
 * 列表，但 3D 地球视图既有归档件（`ui/map/globe/host/GlobeHostController`）是战役回放
 * 地球仪，未暴露行迹投影接缝。本端口把「地理坐标 → 视图平面投影」抽象出去：生产实现接
 * 真实地球仪相机，测试 / 装配期接内存确定性假实现；宿主只依赖本端口接口，不感知投影来源。
 *
 * 边界口径：
 * - 端口只回投影结果表；无坐标 / 越界 / 非有限条目直接从结果过滤，**被过滤条数不在返回值
 *   内回传**，由调用方在返回值外自行计数（对应 `TravelTraceHost` 的 “N 条无坐标” 汇总）。
 * - 本件不读时钟、不取随机数、不碰 Android / Compose；投影数学口径由假实现固定，便于单测
 *   钉具体期望值。
 */
interface GlobeTracePort {

    /**
     * 把一组地理坐标投影到视图平面。
     *
     * @param points 待投影坐标；无坐标 / 越界条目由实现直接过滤，不计入返回表
     * @param fov 视场角（度）；取值越界由实现钳制到约定区间，不抛穿透
     * @return 投影结果表；顺序与输入中合法条目一致，被过滤条目不出现在表内
     */
    fun project(points: List<GeoPoint>, fov: Float): List<ProjectedPoint>
}

/**
 * 地理坐标点（领域类型，不携带平台位置句柄）。
 *
 * @param lat 纬度（十进制度，约定 [-90, 90]）
 * @param lon 经度（十进制度，约定 [-180, 180]）
 */
data class GeoPoint(
    val lat: Double,
    val lon: Double,
)

/**
 * 单点投影结果。
 *
 * @param x 平面归一化横坐标（视图中心为 0）
 * @param y 平面归一化纵坐标（视图中心为 0，屏幕 y 轴向下）
 * @param visible 是否落在朝向相机的一侧；背面半球置 `false`，宿主只画可见点
 */
data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val visible: Boolean,
)

/**
 * 内存确定性假实现：等距矩形投影（equirectangular），供装配期与单测使用。
 *
 * 固定口径（测试按此钉具体值，生产实现可换真实相机投影而不动宿主契约）：
 * - 合法条目：`lat ∈ [-90, 90]`、`lon ∈ [-180, 180]` 且两者有限；其余直接过滤，不回计数。
 * - 归一化：`nx = (lon + 180) / 360 * 2 - 1`，`ny = 1 - (lat + 90) / 180 * 2`。
 * - 视场缩放：`k = fov.coerceIn(18f, 180f) / 180`，`x = nx * k`，`y = ny * k`。
 * - 可见性：`nx² + ny² ≤ 1` 判近半球；背面半球保留投影坐标但 `visible = false`。
 */
class InMemoryGlobeTracePort : GlobeTracePort {

    override fun project(points: List<GeoPoint>, fov: Float): List<ProjectedPoint> {
        val k = fov.coerceIn(18f, 180f) / 180f
        return points.mapNotNull { point ->
            if (!point.lat.isFinite() || !point.lon.isFinite()) return@mapNotNull null
            if (point.lat < LAT_MIN || point.lat > LAT_MAX) return@mapNotNull null
            if (point.lon < LON_MIN || point.lon > LON_MAX) return@mapNotNull null

            val nx = ((point.lon + 180.0) / 360.0) * 2.0 - 1.0
            val ny = 1.0 - ((point.lat + 90.0) / 180.0) * 2.0
            val visible = nx * nx + ny * ny <= NEAR_HEMISPHERE_TOLERANCE
            ProjectedPoint(
                x = (nx * k).toFloat(),
                y = (ny * k).toFloat(),
                visible = visible,
            )
        }
    }

    private companion object {
        const val LAT_MIN = -90.0
        const val LAT_MAX = 90.0
        const val LON_MIN = -180.0
        const val LON_MAX = 180.0
        const val NEAR_HEMISPHERE_TOLERANCE = 1.0 + 1e-9
    }
}
