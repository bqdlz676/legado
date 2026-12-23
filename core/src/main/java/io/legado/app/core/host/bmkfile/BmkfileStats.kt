package io.legado.app.core.host.bmkfile

/**
 * 文件名规划统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 规划成功数 = 规则合规并产出建议名的次数；
 * - 分批规划数 = 行数超过单批上限、需要切分的次数；
 * - 单批规划数 = 单批即可装下的次数；
 * - 非法规则数 = 前缀 / 扩展名 / 批大小不合规的次数；
 * - 空文本次数 = 收到空导出文本的次数；
 * - 复位次数 = Reset 事件累计。
 */
data class BmkfileStats(
    val eventTotal: Int = 0,
    val plannedCount: Int = 0,
    val batchPlanCount: Int = 0,
    val singlePlanCount: Int = 0,
    val invalidRuleCount: Int = 0,
    val emptyTextCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "plannedCount" to plannedCount,
        "batchPlanCount" to batchPlanCount,
        "singlePlanCount" to singlePlanCount,
        "invalidRuleCount" to invalidRuleCount,
        "emptyTextCount" to emptyTextCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BmkfileStats = BmkfileStats()
    }
}
