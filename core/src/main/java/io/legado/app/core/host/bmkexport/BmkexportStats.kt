package io.legado.app.core.host.bmkexport

/**
 * 书签导出统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 导出条数 = 成功拼成落盘行的书签总数；
 * - 丢弃条数 = 字段非法或标题为空而未入文的书签总数；
 * - 非法条数 = 章节下标或偏移为负的入参；
 * - 空输入次数 = 收到空书签列表的次数；
 * - 复位次数 = Reset 事件累计。
 */
data class BmkexportStats(
    val eventTotal: Int = 0,
    val exportedCount: Int = 0,
    val droppedCount: Int = 0,
    val invalidCount: Int = 0,
    val emptyInputCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "exportedCount" to exportedCount,
        "droppedCount" to droppedCount,
        "invalidCount" to invalidCount,
        "emptyInputCount" to emptyInputCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BmkexportStats = BmkexportStats()
    }
}
