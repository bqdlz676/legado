package io.legado.app.core.textmetrics.fit

/**
 * 排版装填结果：每页行数、总页数，以及当前页放不下、必须保留的尾部文本。
 * overflow 绝不丢弃，由后续页继续装填。
 */
data class FitPlan(
    val linesPerPage: Int,
    val pages: Int,
    val overflow: String
)
