package io.legado.app.core.host.orchidleaf

/**
 * 兰叶排布统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 叶数或本宽为零的空态次数；trimCount = 累计判需减叶次数；
 * leafTotal = 累计参与测算的叶数；widthTotal = 累计参与测算的本宽。
 */
data class OrchidLeafStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val trimCount: Int = 0,
    val leafTotal: Int = 0,
    val widthTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "trimCount" to trimCount,
        "leafTotal" to leafTotal,
        "widthTotal" to widthTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OrchidLeafStats = OrchidLeafStats()
    }
}
