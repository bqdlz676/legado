package io.legado.app.core.host.creasedepth

/**
 * 折痕深度统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * clampedCount = 厚度档位被夹紧次数；shallowCount = 浅痕装配次数；
 * deepCount = 深痕装配次数；pressCount = 触字压阈次数。
 */
data class CreasedepthStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val shallowCount: Int = 0,
    val deepCount: Int = 0,
    val pressCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "shallowCount" to shallowCount,
        "deepCount" to deepCount,
        "pressCount" to pressCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CreasedepthStats = CreasedepthStats()
    }
}
