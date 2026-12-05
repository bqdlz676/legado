package io.legado.app.core.a2.dag2

/**
 * DAG 内核算件 · 数据模型（辅助件）。
 *
 * 纯算口径：不持线程、不做 IO、不读系统时钟、无可变全局；三态全部用枚举，不散字符串。
 * 本包与 dag2 之外的任何 a2 包互不 import。
 */

/**
 * 三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 入参合法，拓扑排序 / 环检测正常完成，无推定、钳制、非法情形。
 * - [ASSUMED] 空图推定态：节点总数 ≤0，回执空基线，不冒充有效拓扑序。
 * - [CLAMPED] 平行重复边钳重态：同一条有向边出现多次，只保留一条参与入度统计。
 * - [INVALID] 非法输入态：边端点越界 [0, nodeCount)；回执空结果，不进正式统计口径。
 */
enum class DagMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 有向边（不可变）：[from] → [to]；节点编号须落在 [0, nodeCount) 内。
 *
 * @param from 源节点编号
 * @param to 目标节点编号
 */
data class DagEdge2(val from: Int, val to: Int)

/**
 * 拓扑结果只读快照：供统计画像件与上层对账使用。
 *
 * @param order 拓扑序；入度归零队列按节点号升序取队首，同入度保号序稳定
 * @param cycle 环路径；无环为空表；有环时首尾相接（末节点回到环首节点）
 * @param remaining 未被拓扑序消去的残留节点（卷入环的节点），按号升序
 * @param mark 最近一次计算的回执三态标记
 */
data class TopoResult2(
    val order: List<Int>,
    val cycle: List<Int>,
    val remaining: List<Int>,
    val mark: DagMark2,
)
