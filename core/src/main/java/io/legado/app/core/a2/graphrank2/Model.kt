package io.legado.app.core.a2.graphrank2

/**
 * 书内引用 / 人物关系图打分内核 · 数据模型（辅助件）。
 *
 * 纯函数纯数据：不持线程、不做 IO、不读文件；三态全部用枚举，不散字符串。
 * 本包与 graphrank2 之外的任何 a2 包互不 import。
 */

/** 三态标记：assumed / clamped / invalid，另设 [PLAIN] 为正常态。 */
enum class Mark2 {
    /** 正常打分节点，无推定 / 钳制 / 非法情形。 */
    PLAIN,

    /** 分数由兜底路径推定（如悬空节点均分回补），仅供参考。 */
    ASSUMED,

    /** 阻尼系数 / 迭代上限越界被钳回合法区间。 */
    CLAMPED,

    /** 输入非法（空图、空节点标识等），分数不可用于排序。 */
    INVALID,
}

/**
 * 图节点（不可变）。
 *
 * @param id 节点稳定标识；空白在打分时丢弃。
 * @param weight 节点自身权重，默认 1.0。
 */
data class GraphNode(
    val id: String,
    val weight: Double = 1.0,
)

/**
 * 有向边（不可变）：从 [from] 指向 [to]，带传递权重。
 *
 * @param from 源节点标识。
 * @param to 目标节点标识。
 * @param weight 边权重，默认 1.0；负值按 0 计。
 */
data class GraphEdge(
    val from: String,
    val to: String,
    val weight: Double = 1.0,
)

/**
 * 单节点打分行（不可变）。
 *
 * @param id 节点标识。
 * @param score PageRank 得分，归一化口径下全图得分和约等于 1。
 * @param mark 三态标记。
 */
data class NodeRank(
    val id: String,
    val score: Double,
    val mark: Mark2,
)

/**
 * 一轮图打分的只读回执。
 *
 * @param ranks 按得分降序的节点分行。
 * @param iterations 实际迭代轮数。
 * @param converged 是否在容差内收敛；触达迭代上限仍未收敛为 false。
 * @param danglingCount 悬空节点（无出边）个数。
 * @param invalid 本轮输入是否非法；非法时 [ranks] 为空。
 */
data class RankResult(
    val ranks: List<NodeRank>,
    val iterations: Int,
    val converged: Boolean,
    val danglingCount: Int,
    val invalid: Boolean,
)
