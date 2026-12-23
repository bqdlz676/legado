package io.legado.app.core.prefetch.report

/** 规划结果汇总：任务数、总字节、被跳过章节数 */
data class PlanReport(
    val tasks: Int,
    val totalBytes: Long,
    val skipped: Int
)
