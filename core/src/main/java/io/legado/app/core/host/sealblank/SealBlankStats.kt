package io.legado.app.core.host.sealblank

/**
 * 空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；noneCount = 无印章次数；
 * zeroSizeCount = 尺寸为零次数；invalidPaperCount = 纸色非法次数；
 * validCount = 齐备可用次数；recoveredCount = 越界兜底收回次数。
 */
data class SealBlankStats(
    val eventTotal: Int = 0,
    val noneCount: Int = 0,
    val zeroSizeCount: Int = 0,
    val invalidPaperCount: Int = 0,
    val validCount: Int = 0,
    val recoveredCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "noneCount" to noneCount,
        "zeroSizeCount" to zeroSizeCount,
        "invalidPaperCount" to invalidPaperCount,
        "validCount" to validCount,
        "recoveredCount" to recoveredCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SealBlankStats = SealBlankStats()
    }
}
