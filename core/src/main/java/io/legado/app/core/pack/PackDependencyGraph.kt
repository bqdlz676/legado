package io.legado.app.core.pack

/**
 * 内容包依赖图：拓扑加载顺序、缺依赖诊断、依赖环检测、版本约束比对。
 *
 * 纯函数内核：输入一批 [PackSpec]，输出加载顺序与诊断；不碰磁盘 / 网络 / 时钟。
 * 依赖口径复用 [PackSpec.requires] 与 [PackSpec.depVersions]，不另立第二份依赖表。
 * 版本口径为语义化简化：取串内数字段逐段比较，非数字段忽略；段数不足补 0。
 */
object PackDependencyGraph {

    /** 缺依赖记录：依赖方声明了一个未登记的包。 */
    data class Missing(
        val dependant: String,
        val missingId: String,
        val minVersion: String?,
    )

    /**
     * 解析结论。
     *
     * @param loadOrder 依赖在前的拓扑序；存在环 / 缺依赖时，能确定的部分仍按序给出。
     * @param missing 未登记的依赖。
     * @param cycles 成环的包组（每组为环上节点 id）。
     * @param unsatisfied 版本不满足最低约束的诊断文案。
     */
    data class Resolution(
        val loadOrder: List<String>,
        val missing: List<Missing>,
        val cycles: List<List<String>>,
        val unsatisfied: List<String>,
    )

    /** 解析一批清单的依赖图。 */
    fun resolve(specs: List<PackSpec>): Resolution {
        val byId = specs.associate { it.packId to it }
        val missing = ArrayList<Missing>()
        val unsatisfied = ArrayList<String>()

        // 边：被依赖包 -> 依赖方；入度 = 依赖方已登记的前置数。
        val dependants = HashMap<String, MutableList<String>>()
        val indegree = HashMap<String, Int>()
        specs.forEach { indegree[it.packId] = 0 }

        for (spec in specs) {
            for (depId in spec.requires) {
                val minVersion = spec.depVersions[depId]
                if (depId !in byId) {
                    missing.add(Missing(spec.packId, depId, minVersion))
                    continue
                }
                val installed = byId.getValue(depId)
                if (!satisfies(installed.version, minVersion)) {
                    unsatisfied.add(
                        "${spec.packId} 依赖 $depId 需 ≥$minVersion，实际 ${installed.version}",
                    )
                }
                indegree[spec.packId] = (indegree[spec.packId] ?: 0) + 1
                dependants.getOrPut(depId) { ArrayList() }.add(spec.packId)
            }
        }

        // Kahn 拓扑：入度 0 先出，被依赖方先于依赖方加载。
        val queue = ArrayDeque(indegree.filterValues { it == 0 }.keys)
        val order = ArrayList<String>()
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            order.add(node)
            for (dependant in dependants[node].orEmpty()) {
                val next = (indegree[dependant] ?: 0) - 1
                indegree[dependant] = next
                if (next == 0) queue.add(dependant)
            }
        }

        val remaining = indegree.filterValues { it > 0 }.keys.sorted()
        val cycles = if (remaining.isEmpty()) emptyList() else listOf(remaining)

        return Resolution(
            loadOrder = order,
            missing = missing,
            cycles = cycles,
            unsatisfied = unsatisfied,
        )
    }

    /** 已装版本是否满足最低版本约束；minVersion 为空视为只要求在场。 */
    fun satisfies(version: String, minVersion: String?): Boolean {
        if (minVersion.isNullOrBlank()) return true
        return compareVersions(version, minVersion) >= 0
    }

    /** 语义化简化比较：数字段逐段比；a>b 返 1，a<b 返 -1，相等返 0。 */
    fun compareVersions(a: String, b: String): Int {
        val sa = segments(a)
        val sb = segments(b)
        val len = maxOf(sa.size, sb.size)
        for (i in 0 until len) {
            val x = sa.getOrElse(i) { 0 }
            val y = sb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    /** 取版本串数字段；非数字段忽略，段数不足由比较侧补 0。 */
    private fun segments(version: String): List<Long> =
        Regex("\\d+").findAll(version).map { it.value.toLong() }.toList()
}
