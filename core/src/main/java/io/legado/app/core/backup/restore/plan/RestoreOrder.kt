package io.legado.app.core.backup.restore.plan

/**
 * 恢复顺序编排结果（不可变）。
 *
 * @property ordered 拓扑序：依赖实体先于被依赖实体；同层按实体名字典序升序，保证同输入两次结果一致。
 * @property cycleMembers 成环实体留痕：Kahn 摘不干净的环上实体，按字典序补出并记录于此；空表表示无环。
 */
data class RestoreOrder(
    val ordered: List<String>,
    val cycleMembers: List<String>,
) {
    /** 是否存在依赖环。 */
    fun hasCycle(): Boolean = cycleMembers.isNotEmpty()

    companion object {
        /**
         * 按依赖做拓扑排序；有环不抛错——环上剩余实体按实体名字典序依次补出，并记入
         * [RestoreOrder.cycleMembers] 留痕供上层复核。
         *
         * 依赖表里指向未知实体名的边按悬空边处理（不建边）；未知实体的合法性归 PlanGuard 裁决。
         */
        fun plan(steps: List<RestoreStep>): RestoreOrder {
            val byEntity = steps.associateBy { it.entity }
            val indegree = HashMap<String, Int>()
            val dependents = HashMap<String, MutableList<String>>()
            byEntity.keys.forEach { indegree[it] = 0 }

            steps.forEach { step ->
                step.dependsOn.forEach { dep ->
                    // 自依赖也是环：入度自增但不建出边，Kahn 永远摘不掉，最后落进 cycleMembers 留痕；
                    // 直接跳边会把「表里写了自己依赖自己」的坏数据当成正常实体排进去。
                    if (dep == step.entity) {
                        indegree[step.entity] = (indegree[step.entity] ?: 0) + 1
                    } else if (dep in byEntity) {
                        dependents.getOrPut(dep) { mutableListOf() }.add(step.entity)
                        indegree[step.entity] = (indegree[step.entity] ?: 0) + 1
                    }
                }
            }

            val ready = indegree.filterValues { it == 0 }.keys.toMutableList()
            val ordered = mutableListOf<String>()
            while (ready.isNotEmpty()) {
                ready.sort()
                val next = ready.removeAt(0)
                ordered.add(next)
                dependents[next].orEmpty().forEach { dependent ->
                    indegree[dependent] = (indegree[dependent] ?: 1) - 1
                    if (indegree[dependent] == 0) ready.add(dependent)
                }
            }

            val leftover = byEntity.keys.filter { it !in ordered }.sorted()
            if (leftover.isNotEmpty()) ordered.addAll(leftover)
            return RestoreOrder(ordered = ordered, cycleMembers = leftover)
        }
    }
}
