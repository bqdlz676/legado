package io.legado.app.core.bookidentity.merge

/**
 * 报告组装：统计被并入数量，unmatched = total - 并入数；负值夹紧到 0，防御脏数据。
 */
object ReportBuilder {

    /** 统计所有方案里被并入的记录总数；重复计入的下标不额外去重，保持与方案一致。 */
    private fun mergedCount(plans: List<MergePlan>): Int =
        plans.sumOf { it.dropIndexes.size }

    /**
     * 组装入口：total 为参与合并的记录总数；unmatched 小于 0 时夹到 0，
     * 防止方案数与总数口径不一致时出现负计数。
     */
    fun build(plans: List<MergePlan>, total: Int): MergeReport {
        val merged = mergedCount(plans)
        val unmatched = (total - merged).coerceAtLeast(0)
        return MergeReport(plans = plans, unmatched = unmatched)
    }
}
