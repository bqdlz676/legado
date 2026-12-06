package io.legado.app.core.settingsdeepen.deps

/**
 * 依赖拓扑排序：父开关先于子项确定顺序；成环拒绝并回带环上路径（纯 JVM，无反射无线程）。
 *
 * 为什么用 Kahn 入度剥壳而不是 DFS 上色：入度为 0 的节点先出队，天然给出「无前置依赖」
 * 的稳定起点；剩余未处理节点即环所在，再沿边回捞环路径，原因可直接展示给用户。
 */
object DepsTopology {

    /** 拓扑结果封闭族：有序结论或成环驳回，二选一，不出现半成环的半成品顺序。 */
    sealed interface Outcome {

        /** 拓扑序确定：[ordered] 中父节点恒在其子节点之前；同层按键名排序保证可复现。 */
        data class Ordered(val ordered: List<String>) : Outcome

        /** 成环驳回：[cycle] 为环上节点路径（闭合末点回到首点），[reason] 为人读原因。 */
        data class Cyclic(val cycle: List<String>, val reason: String) : Outcome
    }

    /**
     * 对建图通过的图求拓扑序。
     *
     * @param graph 建图结果；非 [DepsBuildOutcome.Built] 时按图未建成驳回，不猜顺序。
     */
    fun order(graph: DepsBuildOutcome): Outcome {
        val built = graph as? DepsBuildOutcome.Built
            ?: return Outcome.Cyclic(emptyList(), "依赖图未建成，无法求拓扑序")

        val indegree = mutableMapOf<String, Int>()
        built.nodes.keys.forEach { indegree[it] = 0 }
        built.edges.forEach { edge ->
            indegree[edge.child] = (indegree[edge.child] ?: 0) + 1
        }

        // 同层候选按键名升序入队：不依赖清单输入顺序，两次入参相同必得同一顺序。
        val queue = ArrayDeque(indegree.filterValues { it == 0 }.keys.sorted())
        val ordered = mutableListOf<String>()

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            ordered.add(current)
            built.childrenOf(current).sorted().forEach { child ->
                val left = (indegree[child] ?: 0) - 1
                indegree[child] = left
                if (left == 0) queue.add(child)
            }
        }

        if (ordered.size == built.nodes.size) {
            return Outcome.Ordered(ordered = ordered.toList())
        }

        // 剩余节点均在环上；沿边回捞一条环路径，避免只报「有环」而不给定位。
        val cycle = extractCycle(built, indegree.keys - ordered.toSet())
        return Outcome.Cyclic(cycle = cycle, reason = "依赖成环，无法确定拓扑序: ${cycle.joinToString(" -> ")}")
    }

    /** 在残留节点内沿边走，回到起点即得一条环路径；残留为 DAG 剩余环节点，必能回绕。 */
    private fun extractCycle(graph: DepsBuildOutcome.Built, remaining: Set<String>): List<String> {
        val start = remaining.sorted().firstOrNull() ?: return emptyList()
        val path = mutableListOf<String>()
        val visited = mutableSetOf<String>()
        var current: String? = start
        while (current != null && visited.add(current)) {
            path.add(current)
            current = graph.childrenOf(current).firstOrNull { it in remaining }
        }
        if (current != null) path.add(current)
        return path
    }
}
