package io.legado.app.core.readingdeepen.balance

/**
 * 行长均衡留痕封闭族：选断点口径、兜底路径都落明确结论。
 *
 * 为什么兜底单独留痕：极端窄宽下退化为单字一行，是容量约束的结果而不是均衡算法
 * 失败；回查时要能把「算法摊齐」与「被迫逐字」分开统计。
 */
sealed interface BalanceTrace {

    /** 方差最小化选断点完成；[targetLines] 为实际落版行数，[variance] 为行宽总体方差。 */
    data class VarianceChosen(val targetLines: Int, val variance: Double) : BalanceTrace

    /** 极端窄宽兜底：单字一行；[charCount] 为逐字行数。 */
    data class NarrowFallback(val charCount: Int) : BalanceTrace

    /** 文字短于目标行数：无法切出那么多行，按实际可切行数落版。 */
    data class InsufficientText(val requestedLines: Int, val actualLines: Int) : BalanceTrace

    /** 入参非法（容量 ≤0）；不出均衡结果。 */
    data class InvalidParameter(val reason: String) : BalanceTrace
}
