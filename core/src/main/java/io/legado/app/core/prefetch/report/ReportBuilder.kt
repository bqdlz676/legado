package io.legado.app.core.prefetch.report

import io.legado.app.core.prefetch.plan.PrefetchTask

/** 报告构建器：从任务列表与跳过计数生成汇总报告 */
object ReportBuilder {

    /**
     * 汇总任务条数与估算字节总和，连同跳过数组成报告。
     * 为什么单独 builder：规划与汇报分层，后续报告口径调整只需改这里，不影响调度决策。
     */
    fun build(tasks: List<PrefetchTask>, skipped: Int): PlanReport {
        val totalBytes = tasks.sumOf { it.estimatedBytes }
        return PlanReport(tasks = tasks.size, totalBytes = totalBytes, skipped = skipped)
    }
}
