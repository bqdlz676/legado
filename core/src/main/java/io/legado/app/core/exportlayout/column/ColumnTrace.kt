package io.legado.app.core.exportlayout.column

/**
 * 分栏留痕封闭族：均衡选点、降级拆段、非法入参、空输入分别落明确结论。
 *
 * 为什么降级单独留痕：段被拆开是硬约束失败后的被迫路径，回查时要能把
 * 「整段归栏成功」与「被迫跨段」分开统计，不能混成一种结果。
 */
sealed interface ColumnTrace {

    /** 双栏按高差最小化选点完成；[leftLines]/[rightLines] 为两栏行高。 */
    data class Balanced(val leftLines: Int, val rightLines: Int) : ColumnTrace

    /** 段不跨栏硬约束失败：段 [paraId] 被降级拆到两栏；[fitLines] 为塞进左栏的行数。 */
    data class ParagraphSplitFallback(val paraId: Int, val fitLines: Int) : ColumnTrace

    /** 入参非法（栏容量 ≤0）；不出分栏结果。 */
    data class InvalidParameter(val reason: String) : ColumnTrace

    /** 空输入：无段落可排。 */
    object EmptyInput : ColumnTrace
}
