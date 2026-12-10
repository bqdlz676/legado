package io.legado.app.core.kinsoku.report

/**
 * 整批断点调整报告：聚合每条记录并提供非法/移动计数，供调试与排版回显使用。
 */
data class AdjustReport(val records: List<AdjustRecord>) {

    /** 触发禁则、进入调整流程的记录数；报告层不持有规则，口径为提交上来的记录总数。 */
    fun illegalCount(): Int = records.size

    /** 实际发生位移的记录数：调整后位置与原位置不同即计为已移动。 */
    fun movedCount(): Int = records.count { it.from != it.to }
}
