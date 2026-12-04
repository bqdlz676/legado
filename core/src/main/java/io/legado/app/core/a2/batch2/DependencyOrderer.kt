package io.legado.app.core.a2.batch2

/**
 * 拓扑排序回执：有序条目清单、检出环路条数、未解析依赖条数。
 *
 * 为什么环路与未解析依赖随回执带出：上层要区分「顺序排不开」与「依赖指空」两类问题，
 * 前者靠拆环兜底，后者要回查依赖登记，混在一个布尔值里无法分别处置。
 */
data class TopoOrderResult(
    val ordered: List<ChangeEntry>,
    val cycles: Int,
    val unresolvedDeps: Int,
)

/**
 * 依赖顺序支路：按 dependsOn 做 Kahn 拓扑排序，环路按影响面降序拆环兜底。
 *
 * 为什么拆环而不是失败退出：批处理要在本轮给出可执行顺序，死锁条目不能整批搁置；
 * 拆环后仍按影响面落位，同时把环路痕迹计入统计供上层后续解耦。
 */
class DependencyOrderer {

    private var runs: Long = 0L
    private var cycleRuns: Long = 0L
    private var unresolved: Long = 0L
    private var invalidRuns: Long = 0L

    /**
     * 对一组条目排依赖顺序：先剔畸形，再建索引与反向邻接，拓扑不成的剩余条目拆环补齐。
     *
     * 为什么依赖指向缺失键只计数不判死：外部登记的依赖可能尚未入集，本轮按软依赖放过，
     * 留未解析计数供对账，避免单条悬空依赖卡住整批顺序。
     */
    fun order(entries: List<ChangeEntry>): TopoOrderResult {
        runs++
        val valid = entries.filter { it.key.isNotBlank() && it.impact >= 0 }
        if (valid.size < entries.size) invalidRuns++
        if (valid.isEmpty()) {
            return TopoOrderResult(ordered = emptyList(), cycles = 0, unresolvedDeps = 0)
        }

        val byKey = valid.associateBy { it.key }
        var unresolvedCount = 0
        val indegree = HashMap<String, Int>()
        val dependents = HashMap<String, MutableList<String>>()

        for (entry in valid) {
            var knownDeps = 0
            for (dep in entry.dependsOn) {
                if (byKey.containsKey(dep)) {
                    knownDeps++
                    dependents.getOrPut(dep) { mutableListOf() }.add(entry.key)
                } else {
                    unresolvedCount++
                }
            }
            indegree[entry.key] = knownDeps
        }

        val queue = ArrayDeque(
            valid.filter { (indegree[it.key] ?: 0) == 0 }.map { it.key },
        )
        val ordered = ArrayList<ChangeEntry>(valid.size)
        val used = LinkedHashSet<String>()

        while (queue.isNotEmpty()) {
            val key = queue.removeFirst()
            if (!used.add(key)) continue
            ordered.add(byKey.getValue(key))
            for (child in dependents[key].orEmpty()) {
                val next = (indegree[child] ?: 0) - 1
                indegree[child] = next
                if (next == 0) queue.addLast(child)
            }
        }

        val remaining = valid.filter { it.key !in used }.sortedByDescending { it.impact }
        val cycleCount = remaining.size
        if (remaining.isNotEmpty()) {
            ordered.addAll(remaining)
        }

        cycleRuns += cycleCount.toLong()
        unresolved += unresolvedCount.toLong()
        return TopoOrderResult(
            ordered = ordered,
            cycles = cycleCount,
            unresolvedDeps = unresolvedCount,
        )
    }

    /** 取排序侧计数只读快照；分批与截尾计数归调度内核，此处归零。 */
    fun snapshot(): SchedulingStats = SchedulingStats(
        runs = 0L,
        batches = 0L,
        placed = 0L,
        dropped = 0L,
        invalid = invalidRuns,
        cycles = cycleRuns,
        unresolved = unresolved,
    )
}
