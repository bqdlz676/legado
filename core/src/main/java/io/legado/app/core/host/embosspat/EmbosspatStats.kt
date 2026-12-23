package io.legado.app.core.host.embosspat

/**
 * 图案排布统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * clampedCount = 间距被夹紧次数；fitCount = 版心内排得下次数；cropCount = 需裁切次数。
 */
data class EmbosspatStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val fitCount: Int = 0,
    val cropCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "fitCount" to fitCount,
        "cropCount" to cropCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: EmbosspatStats = EmbosspatStats()
    }
}
