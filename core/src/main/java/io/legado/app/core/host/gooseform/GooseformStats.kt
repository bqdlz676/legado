package io.legado.app.core.host.gooseform

/**
 * 阵形排布统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 雁数为零或阵角非法的空态次数；trimCount = 累计判需减雁次数；
 * countTotal = 累计参与排布的雁数；angleTotal = 累计参与排布的阵角度数。
 */
data class GooseformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val trimCount: Int = 0,
    val countTotal: Int = 0,
    val angleTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "trimCount" to trimCount,
        "countTotal" to countTotal,
        "angleTotal" to angleTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GooseformStats = GooseformStats()
    }
}
