package io.legado.app.core.host.longtableform

/**
 * 案面形制统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 形制正常且挠度合规；
 * degradedCount = 几何合法但挠度超允许限值；emptyCount = 缺零值（长/宽/厚为零）；
 * invalidCount = 入参非法（负值、NaN、超上限）；zeroThickCount = 板厚为零次数；
 * overLimitCount = 超上限次数；nanCount = 含 NaN 次数。
 */
data class LongtableformStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val zeroThickCount: Int = 0,
    val overLimitCount: Int = 0,
    val nanCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "zeroThickCount" to zeroThickCount,
        "overLimitCount" to overLimitCount,
        "nanCount" to nanCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LongtableformStats = LongtableformStats()
    }
}
