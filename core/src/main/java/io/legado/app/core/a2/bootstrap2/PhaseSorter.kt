package io.legado.app.core.a2.bootstrap2

/**
 * 启动阶段定义：阶段标识、依赖阶段清单、权重与本阶段超时预算。
 *
 * 为什么依赖清单随定义带入：排序要读入度，预算分配要读权重，两条支路共享同一份定义；
 * 拆成多次传参容易在排序与预算之间用错阶段口径。
 *
 * @param id 阶段唯一标识；重复 id 判 Invalid
 * @param deps 前置阶段 id 清单；引用未定义阶段判 Invalid
 * @param weight 预算分配权重；负值落 Clamped，按中性权重记账
 * @param budgetMs 阶段自带超时预算（毫秒）；负值落 Clamped，按 0 记账
 */
data class PhaseDef(
    val id: String,
    val deps: List<String>,
    val weight: Int,
    val budgetMs: Long,
)

/**
 * 阶段编排封闭三态：assumed（依赖无环、口径合法）/ clamped（权重或预算被夹取）/
 * invalid（空序列、重复 id、未知依赖、依赖环；带回退序列）。
 *
 * 为什么环必须返回 Invalid 而不是死循环：Kahn 排序扫不全节点即判环，回退到入参次序，
 * 上层走降级启动路径；禁止抛异常穿出去，禁止用 null 依赖表兜底。
 */
sealed interface PhaseOrder {

    /** 排序完成：执行序列与分层 waves；同层阶段无先后依赖，可并行。 */
    data class Assumed(
        val ordered: List<String>,
        val levels: List<List<String>>,
    ) : PhaseOrder

    /** 脏权重或脏预算被夹取：执行序列仍给出，夹取事实与原因外露。 */
    data class Clamped(
        val ordered: List<String>,
        val levels: List<List<String>>,
        val reason: String,
    ) : PhaseOrder

    /** 非法编排：原因加入退回序列（入参次序），调用方按降级路径启动。 */
    data class Invalid(
        val reason: String,
        val fallbackOrdered: List<String>,
    ) : PhaseOrder
}

/**
 * 启动阶段编排核心件：依赖排序、分层、环检测；纯函数，时钟与 IO 全部外置。
 *
 * 为什么排序收口在一处：入度统计、Kahn 波次、环判定共享同一张依赖图；散到外层
 * 会出现「排序列表与分层波次对不上」的错位。
 */
object PhaseSorter {

    /**
     * 对一批阶段定义出编排结论。
     *
     * 分支顺序：空序列 → Invalid；重复 id → Invalid；未知依赖 → Invalid；
     * 权重/预算脏值记 Clamped；Kahn 扫不全节点 → Invalid 判环；否则出序列与分层。
     */
    fun order(defs: List<PhaseDef>): PhaseOrder {
        if (defs.isEmpty()) {
            return PhaseOrder.Invalid(
                reason = "阶段序列为空：共 0 个阶段，不进入依赖排序。",
                fallbackOrdered = emptyList(),
            )
        }

        val ids = defs.map { it.id }
        if (ids.size != ids.toSet().size) {
            return PhaseOrder.Invalid(
                reason = "阶段 id 重复：$ids。",
                fallbackOrdered = ids,
            )
        }

        val idSet = ids.toSet()
        val unknownDeps = defs.flatMap { it.deps }.filter { it !in idSet }
        if (unknownDeps.isNotEmpty()) {
            return PhaseOrder.Invalid(
                reason = "存在未定义的依赖阶段：${unknownDeps.distinct()}。",
                fallbackOrdered = ids,
            )
        }

        val clampedReasons = mutableListOf<String>()
        defs.forEach { def ->
            if (def.weight < 0) clampedReasons += "阶段 ${def.id} 权重 ${def.weight} 为负，按中性权重记账。"
            if (def.budgetMs < 0L) clampedReasons += "阶段 ${def.id} 预算 ${def.budgetMs} 毫秒为负，按 0 记账。"
        }

        val indegree = ids.associateWith { 0 }.toMutableMap()
        val dependents = mutableMapOf<String, MutableList<String>>()
        defs.forEach { def ->
            def.deps.forEach { dep ->
                dependents.getOrPut(dep) { mutableListOf() }.add(def.id)
                indegree[def.id] = (indegree[def.id] ?: 0) + 1
            }
        }

        var frontier = ids.filter { (indegree[it] ?: 0) == 0 }.sorted()
        val ordered = mutableListOf<String>()
        val levels = mutableListOf<List<String>>()

        while (frontier.isNotEmpty()) {
            levels += frontier
            val next = mutableListOf<String>()
            frontier.forEach { id ->
                ordered += id
                dependents[id].orEmpty().forEach { child ->
                    val rest = (indegree[child] ?: 0) - 1
                    indegree[child] = rest
                    if (rest == 0) next += child
                }
            }
            frontier = next.sorted()
        }

        if (ordered.size < ids.size) {
            val cycled = ids.filter { it !in ordered }
            return PhaseOrder.Invalid(
                reason = "检测到依赖环，未排出节点：$cycled。",
                fallbackOrdered = ids,
            )
        }

        return if (clampedReasons.isEmpty()) {
            PhaseOrder.Assumed(ordered, levels)
        } else {
            PhaseOrder.Clamped(ordered, levels, clampedReasons.joinToString("；"))
        }
    }
}
