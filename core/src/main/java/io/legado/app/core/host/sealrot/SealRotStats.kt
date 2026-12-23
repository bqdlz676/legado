package io.legado.app.core.host.sealrot

/**
 * 旋转统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = Failed 态挡回的事件；
 * invalidCount = 角度 / 宽高非法次数；clampedCount = 宽高越界夹紧次数；
 * rotatedCount = 成功完成一次旋转装配次数；croppedCount = 外接框超出需裁切次数；
 * successCount = 被接受并改了状态的事件。
 */
data class SealRotStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val rotatedCount: Int = 0,
    val croppedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "rotatedCount" to rotatedCount,
        "croppedCount" to croppedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SealRotStats = SealRotStats()
    }
}
