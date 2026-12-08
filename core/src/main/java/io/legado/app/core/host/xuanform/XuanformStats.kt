package io.legado.app.core.host.xuanform

/**
 * 宣纸扩散形态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 半径/不透明为零次数；degradedCount = 过淡或过散次数；readyCount = 成形正常次数；
 * radiusZeroCount = 半径为零次数；opacityZeroCount = 不透明为零次数；
 * faintCount = 极淡次数；wideCount = 极散次数；tooWideCount = 半径超上限被拒次数。
 */
data class XuanformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val radiusZeroCount: Int = 0,
    val opacityZeroCount: Int = 0,
    val faintCount: Int = 0,
    val wideCount: Int = 0,
    val tooWideCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "radiusZeroCount" to radiusZeroCount,
        "opacityZeroCount" to opacityZeroCount,
        "faintCount" to faintCount,
        "wideCount" to wideCount,
        "tooWideCount" to tooWideCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: XuanformStats = XuanformStats()
    }
}
