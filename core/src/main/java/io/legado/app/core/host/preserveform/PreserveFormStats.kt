package io.legado.app.core.host.preserveform

/**
 * 果料形制统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 折算正常次数；
 * invalidCount = 入参非法次数；emptyCount = 鲜果重为零次数；
 * zeroWeightCount = 空果料次数；nanCount = 非有限值次数；
 * moistureInvalidCount = 含水率越界次数；diameterInvalidCount = 果径越界次数。
 */
data class PreserveFormStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val zeroWeightCount: Int = 0,
    val nanCount: Int = 0,
    val moistureInvalidCount: Int = 0,
    val diameterInvalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "zeroWeightCount" to zeroWeightCount,
        "nanCount" to nanCount,
        "moistureInvalidCount" to moistureInvalidCount,
        "diameterInvalidCount" to diameterInvalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PreserveFormStats = PreserveFormStats()
    }
}
