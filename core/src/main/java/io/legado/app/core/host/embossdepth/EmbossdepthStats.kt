package io.legado.app.core.host.embossdepth

/**
 * 压花深度统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * clampedCount = 深度被夹紧次数；plainCount = 零深无压花次数；
 * shallowCount = 浅压次数；deepCount = 中深压次数；hurtCount = 伤纸次数；
 * topSectorCount = 顶光方位装配次数。
 */
data class EmbossdepthStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val plainCount: Int = 0,
    val shallowCount: Int = 0,
    val deepCount: Int = 0,
    val hurtCount: Int = 0,
    val topSectorCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "plainCount" to plainCount,
        "shallowCount" to shallowCount,
        "deepCount" to deepCount,
        "hurtCount" to hurtCount,
        "topSectorCount" to topSectorCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: EmbossdepthStats = EmbossdepthStats()
    }
}
