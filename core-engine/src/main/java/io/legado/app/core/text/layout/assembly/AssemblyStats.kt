package io.legado.app.core.text.layout.assembly

/**
 * 总装统计：阶段执行 / 跳过 / 失败计数，与行、页、问题三类合计。
 *
 * @property stageCount 实际执行阶段数。
 * @property skippedCount 跳过阶段数（未注入、降级连带、阶段自报）。
 * @property failedCount 失败阶段数；单流水线最多 1。
 * @property totalLines 各已执行阶段产出行数合计。
 * @property totalPages 各已执行阶段产出页数合计。
 * @property totalIssues 各已执行阶段报告问题数合计。
 */
data class AssemblyStats(
    val stageCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val totalLines: Int,
    val totalPages: Int,
    val totalIssues: Int,
) {

    companion object {

        /** 全跳过 / 空流水统计：全零，避免 0 被误读成「第 0 阶段有内容」。 */
        val Empty: AssemblyStats = AssemblyStats(0, 0, 0, 0, 0, 0)

        /** 从报告单趟汇总；只累加计数器，不复制阶段产出。 */
        fun from(report: AssemblyReport): AssemblyStats {
            var lines = 0
            var pages = 0
            var issues = 0
            for (record in report.records) {
                lines += record.output.lineCount
                pages += record.output.pageCount
                issues += record.output.issueCount
            }
            return AssemblyStats(
                stageCount = report.executed.size,
                skippedCount = report.skipped.size,
                failedCount = if (report.failedStage == null) 0 else 1,
                totalLines = lines,
                totalPages = pages,
                totalIssues = issues,
            )
        }
    }
}
