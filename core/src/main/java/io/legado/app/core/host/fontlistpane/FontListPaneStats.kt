package io.legado.app.core.host.fontlistpane

/**
 * 字体列表统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 选中不存在家族 / 选中缺失家族等找不到可选对象的动作；
 * - 独占数 = 单选时清除其余选中态的次数（判据②）；
 * - 缺失数 = 新被标记为缺失的字体条数（判据④）；
 * - 非法数 = 载入时 sizeBytes < 0 被归一为 0 的条数（判据⑤）。
 * 本包无改名 / 幂等支路，对应字段不设。
 */
data class FontListPaneStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val exclusiveCount: Int = 0,
    val missingCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "exclusiveCount" to exclusiveCount,
        "missingCount" to missingCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FontListPaneStats = FontListPaneStats()
    }
}
