package io.legado.app.core.a2.migrate2

/**
 * 排序单元：步骤标识及其依赖的其他步骤标识。
 *
 * @param id 步骤标识，与 [MigrationStep.id] 对齐
 * @param deps 本步骤执行前必须先完成的步骤标识；未知依赖在排序时忽略
 */
data class OrderStep(
    val id: String,
    val deps: List<String>,
)

/**
 * 排序结论：拓扑有序 / 存在环。
 *
 * 为什么分两态而不是返空列表：环是结构性故障，不能与「无依赖单步」混为一谈；
 * 上层需要按态分支——有序则分层执行，有环则阻断并报环内成员。
 */
enum class OrderStatus {
    /** 依赖闭环，可按分层结果执行。 */
    ORDERED,

    /** 存在成环依赖，拒绝执行，不死循环。 */
    CYCLIC,
}

/**
 * 拓扑排序回执。
 *
 * @param status 排序结论
 * @param groups 分层拓扑序：同一层内步骤互不依赖，可并行；仅 ORDERED 时非空
 * @param cycleMembers 环内未能排出的步骤标识；无环为空
 * @param parallel 是否存在至少两个同层并列、可并行的步骤
 */
data class OrderResult(
    val status: OrderStatus,
    val groups: List<List<String>>,
    val cycleMembers: List<String>,
    val parallel: Boolean,
)

/**
 * 步骤拓扑排序：Kahn 分层出队；成环检测后拒绝执行；同层无依赖步骤标 parallel。
 *
 * 为什么用分层而不是平铺拓扑序：迁移步骤之间常出现「两组步骤都不互依」的形态，
 * 分层结果直接给出并行批次，上层无需再推一层依赖关系。
 */
object StepOrderer {

    /**
     * 对步骤清单做拓扑分层。
     *
     * @param steps 待排序步骤；依赖标识指向清单内已有步骤才算有效依赖
     */
    fun order(steps: List<OrderStep>): OrderResult {
        val knownIds: Set<String> = steps.map { it.id }.toSet()
        val indegree = mutableMapOf<String, Int>()
        val dependents = mutableMapOf<String, MutableList<String>>()

        for (step in steps) {
            val validDeps = step.deps.filter { it in knownIds }
            indegree[step.id] = validDeps.size
            for (dep in validDeps) {
                dependents.getOrPut(dep) { mutableListOf() }.add(step.id)
            }
        }

        var currentLevel = steps.filter { (indegree[it.id] ?: 0) == 0 }.map { it.id }
        val groups = mutableListOf<List<String>>()
        val consumed = mutableSetOf<String>()

        while (currentLevel.isNotEmpty()) {
            groups += currentLevel
            consumed += currentLevel
            val nextLevel = mutableListOf<String>()
            for (id in currentLevel) {
                for (dependent in dependents[id].orEmpty()) {
                    indegree[dependent] = (indegree[dependent] ?: 0) - 1
                    if ((indegree[dependent] ?: 0) == 0) nextLevel += dependent
                }
            }
            currentLevel = nextLevel
        }

        // Kahn 出队后仍有剩余节点即成环；剩余成员全部列入 cycleMembers 供上层定位。
        if (consumed.size < knownIds.size) {
            return OrderResult(
                status = OrderStatus.CYCLIC,
                groups = emptyList(),
                cycleMembers = knownIds.filter { it !in consumed },
                parallel = false,
            )
        }

        val parallel = groups.any { it.size >= 2 }
        return OrderResult(
            status = OrderStatus.ORDERED,
            groups = groups,
            cycleMembers = emptyList(),
            parallel = parallel,
        )
    }
}
