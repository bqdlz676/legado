package io.legado.app.core.host.pinestep

/**
 * 松族年轮阶段统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法入参次数；
 * emptyCount = 空序列次数；zeroCount = 总宽为零退化次数；readyCount = 正常切段次数。
 */
data class PinestepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val zeroCount: Int = 0,
    val readyCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "zeroCount" to zeroCount,
        "readyCount" to readyCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PinestepStats = PinestepStats()
    }
}
