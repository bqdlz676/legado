package io.legado.app.core.host.bambooform

/**
 * 竹族形态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法骨架次数；
 * emptyCount = 空骨架次数；singleCount = 单节点次数；readyCount = 正常成形次数；
 * forkSeenTotal = 累计观测到的分叉节点数；nodeSeenTotal = 累计观测到的节点总数。
 */
data class BambooformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val singleCount: Int = 0,
    val readyCount: Int = 0,
    val forkSeenTotal: Int = 0,
    val nodeSeenTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "singleCount" to singleCount,
        "readyCount" to readyCount,
        "forkSeenTotal" to forkSeenTotal,
        "nodeSeenTotal" to nodeSeenTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BambooformStats = BambooformStats()
    }
}
