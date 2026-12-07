package io.legado.app.core.host.brocadegrid

/**
 * 锦地压印·版心铺格统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 版心为空次数；degradedCount = 余边过半次数；readyCount = 铺格正常次数；
 * wideRemainderCount = 触发余边过宽提示次数；padCount = 需要补边的正常铺格次数。
 */
data class BrocadegridStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val wideRemainderCount: Int = 0,
    val padCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "wideRemainderCount" to wideRemainderCount,
        "padCount" to padCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BrocadegridStats = BrocadegridStats()
    }
}
