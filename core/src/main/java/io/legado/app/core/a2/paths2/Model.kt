package io.legado.app.core.a2.paths2

/**
 * 最短路径内核算件 · 数据模型（辅助件）。
 *
 * 纯算口径：不持线程、不做 IO、不读系统时钟、无可变全局；三态全部用枚举，不散字符串。
 * 本包与 paths2 之外的任何 a2 包互不 import。
 */

/**
 * 三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 入参合法，BFS / Dijkstra 正常完成，无推定、钳制、非法情形。
 * - [ASSUMED] 空图推定态：节点总数 ≤0，回执空基线，不冒充有效路径。
 * - [CLAMPED] 平行边钳制态：同一 (from, to) 出现多次，只保留权值最小的一条参与松弛。
 * - [INVALID] 非法输入态：端点越界 [0, nodeCount)，或 Dijkstra 出现负权；回执空结果。
 */
enum class PathsMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 带权有向边（不可变）：[from] → [to]，权值 [weight]。
 *
 * BFS 无权口径下 [weight] 忽略；Dijkstra 要求非负。
 *
 * @param from 源节点编号
 * @param to 目标节点编号
 * @param weight 边权（Dijkstra 非负；BFS 不读）
 */
data class PathEdge2(val from: Int, val to: Int, val weight: Int)

/**
 * 路径结果只读快照：供统计画像件与上层对账使用。
 *
 * @param distance 源到目标距离；不可达为 null
 * @param path 源 → 目标节点序；不可达或非法为空表
 * @param reachable 是否可达
 * @param mark 最近一次计算的回执三态标记
 */
data class PathResult2(
    val distance: Int?,
    val path: List<Int>,
    val reachable: Boolean,
    val mark: PathsMark2,
)
