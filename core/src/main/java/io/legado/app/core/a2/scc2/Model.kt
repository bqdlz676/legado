package io.legado.app.core.a2.scc2

/**
 * SCC 内核算件 · 数据模型（辅助件）。
 *
 * 纯算口径：不持线程、不做 IO、不读系统时钟、无可变全局；三态全部用枚举，不散字符串。
 * 本包与 scc2 之外的任何 a2 包互不 import。
 */

/**
 * 三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 入参合法，Tarjan 迭代版正常求出分量，无推定、钳制、非法情形。
 * - [ASSUMED] 空图推定态：节点总数 ≤0，回执空基线，不冒充有效分量划分。
 * - [CLAMPED] 平行重复边钳重态：同一条有向边出现多次，只保留一条参与强连通判定。
 * - [INVALID] 非法输入态：边端点越界 [0, nodeCount)；回执空划分，不进正式统计口径。
 */
enum class SccMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 有向边（不可变）：[from] → [to]；节点编号须落在 [0, nodeCount) 内。
 *
 * @param from 源节点编号
 * @param to 目标节点编号
 */
data class SccEdge2(val from: Int, val to: Int)

/**
 * 强连通分量结果只读快照：供统计画像件与上层对账使用。
 *
 * @param components 分量列表；编号 0..k-1 按根节点首次被 Tarjan 弹出的次序稳定分配，
 *        每个分量内部节点按号升序
 * @param componentOf 节点 → 分量编号映射
 * @param singletonCount 单点分量数（分量规模为 1 的分量个数）
 * @param mark 最近一次计算的回执三态标记
 */
data class SccResult2(
    val components: List<List<Int>>,
    val componentOf: Map<Int, Int>,
    val singletonCount: Int,
    val mark: SccMark2,
)
