package io.legado.app.core.bookidentity.merge

/**
 * 合并结果报告：plans 为已执行方案，unmatched 为未被并入的记录数。
 */
data class MergeReport(
    val plans: List<MergePlan>,
    val unmatched: Int
)
