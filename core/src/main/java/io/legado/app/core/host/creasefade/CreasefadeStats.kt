package io.legado.app.core.host.creasefade

/**
 * 折痕消退统计快照（只读累计，不参与状态判定）。
 *
 * 口径：sampleTotal = Host 收到的取样事件数；invalidCount = 入参非法次数；
 * expiredCount = 年龄超期被夹紧到零的次数；goneCount = 取样即已消失的次数。
 */
data class CreasefadeStats(
    val sampleTotal: Int = 0,
    val invalidCount: Int = 0,
    val expiredCount: Int = 0,
    val goneCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleTotal" to sampleTotal,
        "invalidCount" to invalidCount,
        "expiredCount" to expiredCount,
        "goneCount" to goneCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CreasefadeStats = CreasefadeStats()
    }
}
