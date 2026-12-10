package io.legado.app.core.host.bellclockblank

/**
 * 兜底统计：汇总一批兜底报告的级别分布、类别计数、有限值比例与处置建议。
 * 空输入产出零值报表；计数表对六类 + NORMAL 恒有键，不缺桶。
 */

/** 兜底批量报表。 */
data class BlankStatReport(
    /** 报告总数。 */
    val total: Int,

    /** 正常条目数。 */
    val normalCount: Int,

    /** 待复核（WATCH）条目数。 */
    val watchCount: Int,

    /** 降级（DEGRADED）条目数。 */
    val degradedCount: Int,

    /** 各类别计数，键为 BlankKind。 */
    val kindCounts: Map<BlankKind, Int>,

    /** 安全值全部有限的条目占比 0..1。 */
    val finiteRatio: Double,

    /** 去重后的处置建议，按首次出现顺序排列。 */
    val adviceList: List<String>,

    /** 出现过的降级类别列表。 */
    val degradedKinds: List<BlankKind>,

    /** 待复核条目占比 0..1。 */
    val watchRatio: Double,

    /** 降级条目占比 0..1。 */
    val degradedRatio: Double,

    /** 极巨类条目数。 */
    val oversizeCount: Int,

    /** 极微类条目数。 */
    val tinyCount: Int,

    /** 去重后的处置建议条数。 */
    val adviceCount: Int,

    /** 正常条目占比 0..1。 */
    val normalRatio: Double,

    /** 出现过的不同兜底类别数（含 NORMAL）。 */
    val distinctKindCount: Int,

    /** 是否需要跟进：存在降级或待复核条目即记 true。 */
    val followUpNeeded: Boolean
)

class BlankStats {

    /**
     * 汇总一批兜底报告。
     * 适用条件：reports 来自 BlankHost.resolve / resolveAll；本函数不改写报告。
     */
    fun analyze(reports: List<BlankReport>): BlankStatReport {
        var normal = 0
        var watch = 0
        var degraded = 0
        var finite = 0
        var oversize = 0
        var tiny = 0
        val kindCounts = HashMap<BlankKind, Int>()
        val adviceSeen = LinkedHashSet<String>()
        val degradedKinds = LinkedHashSet<BlankKind>()

        // 逐条归桶：级别计数、类别计数、有限值排查与建议去重同步进行。
        for (r in reports) {
            when (r.level) {
                BlankLevel.NORMAL -> normal += 1
                BlankLevel.WATCH -> watch += 1
                BlankLevel.DEGRADED -> {
                    degraded += 1
                    degradedKinds.add(r.kind)
                }
            }
            kindCounts[r.kind] = (kindCounts[r.kind] ?: 0) + 1
            if (r.kind == BlankKind.OVERSIZE) oversize += 1
            if (r.kind == BlankKind.TINY) tiny += 1
            if (r.safeDiameter.isFinite() && r.safeHeight.isFinite() && r.safeOrifice.isFinite()) {
                finite += 1
            }
            if (r.advice.isNotBlank()) adviceSeen.add(r.advice)
        }

        val finiteRatio = if (reports.isEmpty()) 0.0 else finite.toDouble() / reports.size
        // 级别占比：分母为总条目；空表记 0，避免除零。
        val watchRatio = if (reports.isEmpty()) 0.0 else watch.toDouble() / reports.size
        val degradedRatio = if (reports.isEmpty()) 0.0 else degraded.toDouble() / reports.size
        val normalRatio = if (reports.isEmpty()) 0.0 else normal.toDouble() / reports.size
        // 跟进标记：只要有降级或待复核条目，就需要上游回查，不等到全量跑完。
        val followUpNeeded = degraded > 0 || watch > 0

        return BlankStatReport(
            total = reports.size,
            normalCount = normal,
            watchCount = watch,
            degradedCount = degraded,
            kindCounts = kindCounts,
            finiteRatio = finiteRatio,
            adviceList = adviceSeen.toList(),
            degradedKinds = degradedKinds.toList(),
            watchRatio = watchRatio,
            degradedRatio = degradedRatio,
            oversizeCount = oversize,
            tinyCount = tiny,
            adviceCount = adviceSeen.size,
            normalRatio = normalRatio,
            distinctKindCount = kindCounts.size,
            followUpNeeded = followUpNeeded
        )
    }

    /** 从报表提取待复核与降级的条目类别，供上游决定是否退回补录。 */
    fun needsFollowUp(report: BlankStatReport): List<BlankKind> =
        report.degradedKinds + report.kindCounts.filter { it.key != BlankKind.NORMAL }.keys
}
