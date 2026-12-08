package io.legado.app.core.host.butterwing

/**
 * 蝶翼对称性测算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 两翼皆零的空态次数；mirrorFixCount = 累计需镜像修正次数；
 * widthTotal = 累计参与测算的总翼宽；diffTotal = 累计宽差之和。
 */
data class ButterwingStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val mirrorFixCount: Int = 0,
    val widthTotal: Int = 0,
    val diffTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "mirrorFixCount" to mirrorFixCount,
        "widthTotal" to widthTotal,
        "diffTotal" to diffTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ButterwingStats = ButterwingStats()
    }
}
