package io.legado.app.core.a2.graphrank2

import kotlin.math.abs

/**
 * 书内引用 / 人物关系图打分内核（核心件）。
 *
 * 加权 PageRank 迭代：节点初始均分；每轮按入边权重比例传递上游得分；悬空节点（无出边）
 * 的得分按全图均分回补；相邻两轮最大得分差小于容差即判收敛，触达迭代上限则记未收敛。
 * 纯函数：不持线程、不做 IO、不读文件。
 */
object GraphRanker {

    /**
     * 对关系图跑一轮 PageRank 打分。
     *
     * @param nodes 节点列表；空白标识丢弃，重复标识只保留首次出现。
     * @param edges 有向边列表；指向缺失节点的边忽略，负权边按 0 计。
     * @param damping 阻尼系数，合法区间 [0,1]；越界钳回并记 CLAMPED。
     * @param maxIter 迭代上限；小于 1 钳为 1。
     * @param tolerance 收敛容差；非正取默认 1e-6。
     */
    fun rank(
        nodes: List<GraphNode>,
        edges: List<GraphEdge>,
        damping: Double = 0.85,
        maxIter: Int = 50,
        tolerance: Double = 1e-6,
    ): RankResult {
        val ids = nodes.mapNotNull { it.id.trim().ifBlank { null } }.distinct()
        if (ids.isEmpty()) return RankResult(emptyList(), 0, false, 0, invalid = true)
        val n = ids.size

        val dampingClamped = damping < 0.0 || damping > 1.0
        val d = damping.coerceIn(0.0, 1.0)
        val safeMaxIter = maxIter.coerceAtLeast(1)
        val tol = if (tolerance > 0.0) tolerance else 1e-6

        val outWeight = LinkedHashMap<String, Double>()
        val inEdges = LinkedHashMap<String, MutableList<Pair<String, Double>>>()
        ids.forEach { outWeight[it] = 0.0 }

        edges.forEach { edge ->
            val w = edge.weight.coerceAtLeast(0.0)
            if (outWeight.containsKey(edge.from)) {
                outWeight[edge.from] = outWeight.getValue(edge.from) + w
            }
            if (outWeight.containsKey(edge.to)) {
                inEdges.getOrPut(edge.to) { mutableListOf() }.add(edge.from to w)
            }
        }

        val dangling = ids.filter { (outWeight[it] ?: 0.0) == 0.0 }

        var pr = ids.associateWith { 1.0 / n }.toMutableMap()
        var converged = false
        var iteration = 0

        for (unused in 0 until safeMaxIter) {
            iteration += 1
            val danglingSum = dangling.sumOf { pr.getValue(it) }
            val next = LinkedHashMap<String, Double>()
            for (id in ids) {
                var inSum = 0.0
                inEdges[id]?.forEach { (from, w) ->
                    val ownOut = outWeight[from] ?: 0.0
                    if (ownOut > 0.0) inSum += pr.getValue(from) * w / ownOut
                }
                next[id] = (1.0 - d) / n + d * danglingSum / n + d * inSum
            }
            val delta = ids.maxOf { abs(next.getValue(it) - pr.getValue(it)) }
            pr = next
            if (delta < tol) {
                converged = true
                break
            }
        }

        val mark = if (dampingClamped) Mark2.CLAMPED else Mark2.PLAIN
        val ranks = pr.entries
            .sortedByDescending { it.value }
            .map { NodeRank(it.key, it.value, mark) }

        return RankResult(
            ranks = ranks,
            iterations = iteration,
            converged = converged,
            danglingCount = dangling.size,
            invalid = false,
        )
    }
}
