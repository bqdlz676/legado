package io.legado.app.core.host.warpcheckblank

/**
 * 案面兜底统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 正常输入；
 * emptySurfaceCount = 空案面；zeroThickCount = 零板厚；negativeCount = 负案长；
 * nanCount = 参数全 NaN；oversizeCount = 极巨；tinyCount = 极微。
 * 六类兜底各计一数，便于看哪一类脏输入最多，反哺录入校验。
 */
data class WarpcheckblankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val emptySurfaceCount: Int = 0,
    val zeroThickCount: Int = 0,
    val negativeCount: Int = 0,
    val nanCount: Int = 0,
    val oversizeCount: Int = 0,
    val tinyCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "emptySurfaceCount" to emptySurfaceCount,
        "zeroThickCount" to zeroThickCount,
        "negativeCount" to negativeCount,
        "nanCount" to nanCount,
        "oversizeCount" to oversizeCount,
        "tinyCount" to tinyCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WarpcheckblankStats = WarpcheckblankStats()
    }
}
