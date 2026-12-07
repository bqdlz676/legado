package io.legado.app.core.host.whitenessweight

// 统计件：按方案与失败类型分账；data class 自带相等性，不手写 copy/equals/hashCode。
// Empty 兜底保证快照永不为 null。

/** 累计计数：成功排序按方案分账，失败按错误类型分账，另记 TopK 产出条数。 */
data class WhitenessWeightStats(
    val rankedCount: Int,
    val failedCount: Int,
    val schemeBalancedCount: Int,
    val schemeYieldFirstCount: Int,
    val emptyRecordCount: Int,
    val invalidRecordCount: Int,
    val invalidKCount: Int,
    val topKEmittedCount: Int
) {
    /** 快照即自身：统计不可变。 */
    fun snapshot(): WhitenessWeightStats = this

    companion object {
        /** 空态兜底：全零计数。 */
        val Empty: WhitenessWeightStats = WhitenessWeightStats(
            rankedCount = 0,
            failedCount = 0,
            schemeBalancedCount = 0,
            schemeYieldFirstCount = 0,
            emptyRecordCount = 0,
            invalidRecordCount = 0,
            invalidKCount = 0,
            topKEmittedCount = 0
        )
    }
}
