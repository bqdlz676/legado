package io.legado.app.core.settingsdeepen.deps

/**
 * 依赖边：[parent] 开关关闭时，[child] 子项被级联禁用（纯 JVM 不可变）。
 *
 * 为什么禁自环：parent == child 等于一项依赖自己，拓扑排序必然成环；构造期先拦一道，
 * 把「声明写错」与「真环依赖」分开，原因清单里能直接指出自环边。
 *
 * @param parent 父开关键全限定名。
 * @param child 受管辖子项键全限定名。
 */
data class DepsEdge(
    val parent: String,
    val child: String,
) {
    init {
        require(parent.isNotBlank()) { "DepsEdge.parent 禁空白: [$parent]" }
        require(child.isNotBlank()) { "DepsEdge.child 禁空白: [$child]" }
        require(parent != child) { "DepsEdge 禁自环: $parent" }
    }

    /** 边的稳定串标识；去重与原因回源都按它比对。 */
    fun signature(): String = "$parent -> $child"
}

/**
 * 依赖图建图结果封闭族；建图不抛异常，坏声明全部收敛到 [Rejected] 的原因清单。
 *
 * 为什么不抛：节点 / 边清单来自上层配置或旧备份，坏条目应当被列出来给接线层核对，
 * 而不是第一条错误就中断、漏掉后面的同类问题。
 */
sealed interface DepsBuildOutcome {

    /** 建图通过：节点表与边表均不可变；[nodes] 按键全限定名索引。 */
    data class Built(
        val nodes: Map<String, DepsNode>,
        val edges: List<DepsEdge>,
    ) : DepsBuildOutcome {

        /** 某键是否为图内已知节点；未知键在拓扑 / 级联层按缺键处理，不捏造节点。 */
        fun contains(key: String): Boolean = nodes.containsKey(key)

        /** 取某节点的直接下级；缺键返回空表，调用方不做 null 试探。 */
        fun childrenOf(key: String): List<String> = nodes[key]?.directChildren.orEmpty()
    }

    /** 建图驳回：[reasons] 逐条写明坏条目与原因，顺序按发现顺序保留。 */
    data class Rejected(val reasons: List<String>) : DepsBuildOutcome
}

/**
 * 依赖图建图器：校验节点重名、边端点未知、边重复三类问题（纯 JVM 纯函数）。
 *
 * 为什么三类分开记原因：重名是节点声明冲突，未知端点是接线漏配，重复边是清单冗余；
 * 修复动作不同，混在一条原因里会让接线层无从下手。
 */
object DepsGraph {

    /**
     * 校验并拼图。
     *
     * @param nodes 节点清单；重复键逐条记原因，不静默覆盖先到节点。
     * @param edges 边清单；端点必须命中节点表，重复边逐条记原因。
     */
    fun build(nodes: List<DepsNode>, edges: List<DepsEdge>): DepsBuildOutcome {
        val reasons = mutableListOf<String>()
        val nodeMap = LinkedHashMap<String, DepsNode>()

        nodes.forEach { node ->
            val previous = nodeMap.putIfAbsent(node.key, node)
            if (previous != null) {
                reasons.add("节点重名: ${node.key}")
            }
        }

        val seenEdges = mutableSetOf<String>()
        edges.forEach { edge ->
            if (!nodeMap.containsKey(edge.parent)) {
                reasons.add("边父端点未知: ${edge.signature()}")
            }
            if (!nodeMap.containsKey(edge.child)) {
                reasons.add("边子端点未知: ${edge.signature()}")
            }
            if (!seenEdges.add(edge.signature())) {
                reasons.add("边重复: ${edge.signature()}")
            }
        }

        return if (reasons.isEmpty()) {
            DepsBuildOutcome.Built(nodes = nodeMap.toMap(), edges = edges.toList())
        } else {
            DepsBuildOutcome.Rejected(reasons = reasons.toList())
        }
    }
}
