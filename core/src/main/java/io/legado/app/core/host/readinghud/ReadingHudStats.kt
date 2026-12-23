package io.legado.app.core.host.readinghud

/**
 * 阅读 HUD 统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 被规则拦下不改快照的事件（LOW_BATTERY 态 Toggle 被忽略计入）；
 * 非法数 = 样式非法回落 MINIMAL 的次数；钳制数 = 页码 / 电量越界被夹回区间的次数；
 * 低电量数 = 自动切 LOW_BATTERY 的次数；成功数 = 被接受并落定的读数 / 样式更新。
 */
data class ReadingHudStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val autoLowCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "autoLowCount" to autoLowCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingHudStats = ReadingHudStats()
    }
}
