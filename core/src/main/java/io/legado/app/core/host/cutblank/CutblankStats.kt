package io.legado.app.core.host.cutblank

/**
 * 空态诊断统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * noPagesCount = 页数为零次数；noTiersCount = 档数为零次数；
 * badWidthCount = 档宽为零次数；narrowCount = 档宽偏窄次数；readyCount = 诊断正常次数。
 */
data class CutblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val noPagesCount: Int = 0,
    val noTiersCount: Int = 0,
    val badWidthCount: Int = 0,
    val narrowCount: Int = 0,
    val readyCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "noPagesCount" to noPagesCount,
        "noTiersCount" to noTiersCount,
        "badWidthCount" to badWidthCount,
        "narrowCount" to narrowCount,
        "readyCount" to readyCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CutblankStats = CutblankStats()
    }
}
