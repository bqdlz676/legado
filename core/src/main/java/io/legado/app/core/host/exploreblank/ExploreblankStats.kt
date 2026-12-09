package io.legado.app.core.host.exploreblank

/**
 * 探索空白态批次统计：汇总一批判定结论的成因分布与空态占比。
 * 为什么统计独立成类：Host 只做单条归因，批次口径（各成因计数、空态率、出口分布）在此集中约束。
 * 适用条件：空列表返回零值统计，禁止除零、禁止抛异常。
 */
class ExploreblankStats {

    /** 批次汇总记录：各成因计数与空态占比。 */
    data class ExploreSummary(
        val total: Int,
        val populated: Int,
        val emptyCount: Int,
        val emptyRate: Double,
        val causeDistribution: Map<String, Int>,
    )

    /**
     * 汇总一批判定结论。
     * 为什么空态率分母为总条数：空态占比是探索页体验的直接信号，不能只在空态内部算。
     */
    fun summarize(results: List<ExploreOutcome>): ExploreSummary {
        val host = ExploreblankHost()
        var populated = 0
        results.forEach { outcome ->
            if (outcome is ExploreOutcome.Populated) populated += 1
        }
        val empty = results.size - populated
        val rate = if (results.isEmpty()) 0.0 else empty.toDouble() / results.size
        val distribution = results.groupingBy { host.causeOf(it).name }.eachCount()
        return ExploreSummary(
            total = results.size,
            populated = populated,
            emptyCount = empty,
            emptyRate = rate,
            causeDistribution = distribution,
        )
    }

    /** 统计指定成因的条数：验收要核对五类空态是否都被触发过。 */
    fun countCause(results: List<ExploreOutcome>, cause: ExploreCause): Int =
        results.count { ExploreblankHost().causeOf(it) == cause }

    /** 是否出现过任一加载失败：供质检判断批次要不要回看请求链路。 */
    fun hasAnyLoadFailed(results: List<ExploreOutcome>): Boolean =
        results.any { it is ExploreOutcome.LoadFailed }

    /** 空态结论对应的出口清单：去重排序，供留痕报告罗列。 */
    fun exitLabels(results: List<ExploreOutcome>): List<String> =
        results.map { it.exit.label }.distinct().sorted()

    /** 批次累计条目数：仅统计有内容结论，空列表为 0。 */
    fun totalEntries(results: List<ExploreOutcome>): Int =
        results.filterIsInstance<ExploreOutcome.Populated>().sumOf { it.entryCount }

    /** 是否所有空态都带可用出口：每种非 Populated 结论的出口均已映射，恒为 true。 */
    fun everyEmptyHasExit(results: List<ExploreOutcome>): Boolean =
        results.filterIsInstance<ExploreOutcome>().all { outcome ->
            outcome is ExploreOutcome.Populated || outcome.exit.label.isNotEmpty()
        }
}
