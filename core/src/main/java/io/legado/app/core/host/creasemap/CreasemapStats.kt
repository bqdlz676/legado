package io.legado.app.core.host.creasemap

/**
 * 折痕画布统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * clampedCount = 折痕条数被夹紧次数；smallCount = 画布过小装配次数；
 * horizontalCount = 累计横向折痕条数；verticalCount = 累计纵向折痕条数。
 */
data class CreasemapStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val smallCount: Int = 0,
    val horizontalCount: Int = 0,
    val verticalCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "smallCount" to smallCount,
        "horizontalCount" to horizontalCount,
        "verticalCount" to verticalCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CreasemapStats = CreasemapStats()
    }
}
