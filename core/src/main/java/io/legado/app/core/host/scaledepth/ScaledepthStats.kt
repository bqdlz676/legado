package io.legado.app.core.host.scaledepth

/**
 * 压深评估统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法入参次数；
 * emptyCount = 压深或鳞厚为零的空态次数；deepCount = 过深次数；
 * depthTotal = 累计评估压深；thicknessTotal = 累计评估鳞厚。
 */
data class ScaledepthStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val deepCount: Int = 0,
    val depthTotal: Int = 0,
    val thicknessTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "deepCount" to deepCount,
        "depthTotal" to depthTotal,
        "thicknessTotal" to thicknessTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ScaledepthStats = ScaledepthStats()
    }
}
