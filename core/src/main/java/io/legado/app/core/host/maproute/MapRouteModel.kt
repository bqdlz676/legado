package io.legado.app.core.host.maproute

/**
 * 路线航点（不可变值对象）。
 *
 * @param id 航点唯一标识；同 id 重复点保留先到者
 * @param x 归一化横坐标，合法区间 [0, 1]
 * @param y 归一化纵坐标，合法区间 [0, 1]
 */
data class Waypoint(
    val id: String,
    val x: Float,
    val y: Float,
)

/**
 * 地图路线只读快照：有效航点列表、当前游标、缩放级别。
 *
 * @param points 已过滤越界坐标、已按 id 去重的航点；不足两点时为空表
 * @param cursor 当前航点下标（0 起）
 * @param zoom 缩放级别，钳制在 [0.3, 4.0]
 */
data class RouteState(
    val points: List<Waypoint>,
    val cursor: Int,
    val zoom: Float,
)

/**
 * 地图路线状态机输入事件封闭集合。
 *
 * 视觉层只把路线装载与游标操作翻译成这些事件；归一与判定全部收口在
 * [MapRouteHost]，外部不得就地改快照。
 */
sealed interface MapRouteEvent {

    /** 批量载入航点；越界坐标 / 重复 id 在本事件内归一。 */
    data class DataReady(
        val list: List<Waypoint>,
    ) : MapRouteEvent

    /** 游标前进到下一航点；已在末尾则不动。 */
    data object Advance : MapRouteEvent

    /** 设置缩放级别；越界值由 Host 钳制。 */
    data class SetZoom(
        val zoom: Float,
    ) : MapRouteEvent

    /** 复位到空路线快照；累计统计不清零。 */
    data object Reset : MapRouteEvent
}

/** 事件处置标记：OK 正常通过；REJECTED 被规则拦截；NOOP 游标不动；DROPPED 越界坐标；CLAMPED 缩放钳制；DEDUPED 重复 id；TOO_FEW 不足两点成线。 */
enum class MapRouteMark {

    OK,
    REJECTED,
    NOOP,
    DROPPED,
    CLAMPED,
    DEDUPED,
    TOO_FEW,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class MapRouteStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
