package io.legado.app.core.host.wisterform

/**
 * 花串垂距统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 串数为零或串长非法次数；denseCount = 累计判过密次数；
 * clusterTotal = 累计参与排布的串数；lengthTotal = 累计串长像素；dropTotal = 累计垂距商。
 */
data class WisterformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val denseCount: Int = 0,
    val clusterTotal: Int = 0,
    val lengthTotal: Int = 0,
    val dropTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "denseCount" to denseCount,
        "clusterTotal" to clusterTotal,
        "lengthTotal" to lengthTotal,
        "dropTotal" to dropTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WisterformStats = WisterformStats()
    }
}
