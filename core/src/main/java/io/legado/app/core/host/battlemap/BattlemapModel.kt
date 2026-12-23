package io.legado.app.core.host.battlemap

/**
 * 行军路径模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：给定若干地望点与无向道路，路阻系数乘以两点欧氏距离为路段里程；
 * 在起点与终点之间求最短行军序列；两址之间断链由宿主标 Degraded，不做静默兜底。
 */

/**
 * 一个地望点。
 *
 * @property id 点位标识，同批次内唯一且非空。
 * @property x 平面横坐标。
 * @property y 平面纵坐标。
 */
data class Waypoint(
    val id: String,
    val x: Double,
    val y: Double,
)

/**
 * 一条无向道路。
 *
 * @property from 端点标识。
 * @property to 另一端标识。
 * @property coefficient 路阻系数，不得为负；路段里程 = 系数 × 欧氏距离。
 */
data class Road(
    val from: String,
    val to: String,
    val coefficient: Double,
)

/**
 * 一条最短行军路径。
 *
 * @property sequence 途经点位标识序列，含起点与终点。
 * @property totalMiles 全路径累计里程。
 * @property hops 路段条数，序列长度减一。
 */
data class MarchRoute(
    val sequence: List<String>,
    val totalMiles: Double,
    val hops: Int,
)

/**
 * 行军路径事件回执集合。
 */
sealed interface MapEvent {

    /** 输入一次路径演算：点位 [points]、道路 [roads]、起点 [origin]、终点 [destination]，时刻 [nowMs]。 */
    data class Probe(
        val points: List<Waypoint>,
        val roads: List<Road>,
        val origin: String,
        val destination: String,
        val nowMs: Long,
    ) : MapEvent

    /** 路径结果回执：最短路径只读表 [route]。 */
    data class Result(
        val route: MarchRoute,
    ) : MapEvent
}
