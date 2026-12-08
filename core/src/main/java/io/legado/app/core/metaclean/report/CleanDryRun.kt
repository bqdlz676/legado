package io.legado.app.core.metaclean.report

/**
 * 干跑结果：wouldClean 拟规整项标签，wouldMerge 拟合并项标签。
 * 只产出标签字符串，不真正改动数据。
 */
data class DryRunResult(
    val wouldClean: List<String>,
    val wouldMerge: List<String>
)

/**
 * 依据报告生成干跑计划。
 * limit>0 时标签列表截断到 limit；标签内保留报告原始总数，截断不丢计数；limit<=0 不截断。
 */
object CleanDryRun {

    fun plan(report: CleanReport, limit: Int): DryRunResult {
        val cap = if (limit <= 0) Int.MAX_VALUE else limit
        // 明细项取自冲突列表；总数取报告计数值写进标签，便于截断后仍核对全量规模。
        val clean = report.conflicts.map { "clean: ${it.key} (total ${report.cleaned})" }
        val merge = report.conflicts.map { "merge: ${it.key} (total ${report.merged})" }
        return DryRunResult(clean.take(cap), merge.take(cap))
    }
}
