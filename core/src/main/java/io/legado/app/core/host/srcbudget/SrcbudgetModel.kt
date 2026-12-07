package io.legado.app.core.host.srcbudget

/** 单条待评估规则（输入契约）；负值在 Host 侧判 Failed。 */
data class BudgetRule(val fieldCount: Int, val selectorCount: Int)

/** 单条复杂度结论；exceeded 为空表即未超单项阈值。 */
data class BudgetEntry(
    val index: Int,
    val fieldCount: Int,
    val selectorCount: Int,
    val score: Int,
    val exceeded: List<String>,
)

/** 预算只读快照；totalScore 为各单项分之和。 */
data class BudgetState(
    val entries: List<BudgetEntry>,
    val totalScore: Int,
    val nowMs: Long,
)

/** 事件封闭集合：批量评估 / 复位，预算规则收口在 SrcbudgetHost。 */
sealed interface SrcbudgetEvent {
    /** 批量评估一组规则的复杂度；超阈值记 Degraded 并列出超出项。 */
    data class Assess(val rules: List<BudgetRule>, val nowMs: Long) : SrcbudgetEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : SrcbudgetEvent
}

/** 处置标记：PLAIN 未超限；OVER 有超单项阈值；REJECTED 失败态挡回；FAILED 负值脏数据。 */
enum class SrcbudgetMark { PLAIN, OVER, REJECTED, FAILED }

/** 宿主显式四态：Ready / Degraded（单项或总分超限）/ Empty（无规则）/ Failed（负值）。 */
enum class SrcbudgetStage { Ready, Degraded, Empty, Failed }
