package io.legado.app.core.host.orchidblank

/**
 * 兰叶空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 可补救空态次数；leafZeroCount = 叶数为零次数；
 * lengthIllegalCount = 叶长非法次数；widthZeroCount = 本宽为零次数。
 */
data class OrchidBlankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val leafZeroCount: Int = 0,
    val lengthIllegalCount: Int = 0,
    val widthZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "leafZeroCount" to leafZeroCount,
        "lengthIllegalCount" to lengthIllegalCount,
        "widthZeroCount" to widthZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OrchidBlankStats = OrchidBlankStats()
    }
}
