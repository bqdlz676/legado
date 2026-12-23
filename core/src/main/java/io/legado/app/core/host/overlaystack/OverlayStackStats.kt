package io.legado.app.core.host.overlaystack

/**
 * 浮层栈统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐派单 §5 统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 达栈深上限被拒的推入；重排数 = 同 id 重复置顶；
 * 旁路数 = TOAST 未入栈；挡住数 = 返回键 / 遮罩 / PopTo 被不可关闭层挡住未消费。
 * 本包无丢弃 / 节流 / 合并 / 钳制 / 未知种类支路，对应字段不设。
 */
data class OverlayStackStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val reorderedCount: Int = 0,
    val bypassedCount: Int = 0,
    val blockedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "reorderedCount" to reorderedCount,
        "bypassedCount" to bypassedCount,
        "blockedCount" to blockedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OverlayStackStats = OverlayStackStats()
    }
}
