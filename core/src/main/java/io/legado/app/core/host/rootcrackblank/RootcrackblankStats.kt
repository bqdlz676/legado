package io.legado.app.core.host.rootcrackblank

/** 兜底批次汇总：各场景几件、备案件占比、量程是否全在界内、处置方式分布。 */
data class RootcrackblankStats(
    val total: Int,
    val degradedCount: Int,
    val degradedRatio: Double,
    val byScenario: Map<String, Int>,
    val actionBreakdown: Map<String, Int>,
    val allWithinBounds: Boolean,
    val coveredScenarios: Int,
    val constantsSanityOk: Boolean,
    val hintsComplete: Boolean,
    val avgSafeKnots: Double,
    val policyVersion: String
)

/** 汇总器。空批次返回零结构；占比分母只数批次总件，空批次记 0。 */
class RootcrackblankStatsHost {

    private val host = RootcrackblankHost()

    fun summarize(results: List<RootcrackblankResult>): RootcrackblankStats {
        val degraded = results.count { it.degraded }
        val ratio = if (results.isEmpty()) 0.0 else degraded.toDouble() / results.size
        val byScenario = results.groupingBy { it.scenario.label }.eachCount()
        val actions = results.groupingBy { if (it.degraded) "clamp-or-fallback" else "passthrough" }.eachCount()
        val withinBounds = results.all { host.validateSafe(it) }
        val covered = results.map { it.scenario }.distinct().size
        val avgKnots = if (results.isEmpty()) 0.0 else results.map { it.safeKnotCount }.sum().toDouble() / results.size

        return RootcrackblankStats(
            total = results.size,
            degradedCount = degraded,
            degradedRatio = ratio,
            byScenario = byScenario,
            actionBreakdown = actions,
            allWithinBounds = withinBounds,
            coveredScenarios = covered,
            constantsSanityOk = host.constantsSanityOk(),
            hintsComplete = host.hintsComplete(),
            avgSafeKnots = avgKnots,
            policyVersion = RootcrackblankConst.POLICY_VERSION
        )
    }

    /** 审计批次汇总：按处置动作分组计数，供台账统计兜底换值比例。 */
    fun summarizeAudits(audits: List<RootcrackblankAudit>): Map<String, Int> =
        audits.groupingBy { it.action }.eachCount()

    /** 按场景标签取件；标签未知返回空列表。 */
    fun byLabel(results: List<RootcrackblankResult>, label: String): List<RootcrackblankResult> =
        results.filter { it.scenario.label == label }

    /** 量程校验：径长必须落在上下限闭区间内，备案值天然满足。 */
    private fun inBounds(result: RootcrackblankResult): Boolean = host.validateSafe(result)

    /** 未通过量程校验的件数：正常应为 0，大于 0 说明兜底规则被绕过。 */
    fun outOfBoundsCount(results: List<RootcrackblankResult>): Int =
        results.count { !inBounds(it) }

    /** 备案件标签清单：供台账逐件列场景，合法直通件不进清单。 */
    fun degradedLabels(results: List<RootcrackblankResult>): List<String> =
        results.filter { host.isDegrading(it) }.map { it.scenario.label }
}
