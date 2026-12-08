package io.legado.app.core.host.scaleblank

/**
 * 空态装配统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法入参次数；
 * blankCount = 命中三种空态的总次数；diamZeroCount = 鳞径为零次数；
 * bodyInvalidCount = 版心非法次数；depthZeroCount = 压深为零次数；
 * readyCount = 参数齐备可铺次数。
 */
data class ScaleblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val blankCount: Int = 0,
    val diamZeroCount: Int = 0,
    val bodyInvalidCount: Int = 0,
    val depthZeroCount: Int = 0,
    val readyCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "blankCount" to blankCount,
        "diamZeroCount" to diamZeroCount,
        "bodyInvalidCount" to bodyInvalidCount,
        "depthZeroCount" to depthZeroCount,
        "readyCount" to readyCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ScaleblankStats = ScaleblankStats()
    }
}
