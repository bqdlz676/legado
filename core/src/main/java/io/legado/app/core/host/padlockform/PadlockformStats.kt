package io.legado.app.core.host.padlockform

/**
 * 形制配比统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 任一形制为零次数；readyCount = 齐备估算次数；
 * bodyZeroCount = 锁体尺寸为零次数；springZeroCount = 簧片为零次数；
 * toothZeroCount = 匙齿为零次数；cappedCount = 组合数触顶次数。
 */
data class PadlockformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val readyCount: Int = 0,
    val bodyZeroCount: Int = 0,
    val springZeroCount: Int = 0,
    val toothZeroCount: Int = 0,
    val cappedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "readyCount" to readyCount,
        "bodyZeroCount" to bodyZeroCount,
        "springZeroCount" to springZeroCount,
        "toothZeroCount" to toothZeroCount,
        "cappedCount" to cappedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PadlockformStats = PadlockformStats()
    }
}
