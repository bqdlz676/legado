package io.legado.app.core.host.batwing

/**
 * 蝠翼折纹测算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 翼展或折数为零的空态次数；reduceCount = 累计需减折次数；
 * spanTotal = 累计参与测算的翼展；foldTotal = 累计参与测算的折数。
 */
data class BatwingStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val reduceCount: Int = 0,
    val spanTotal: Int = 0,
    val foldTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "reduceCount" to reduceCount,
        "spanTotal" to spanTotal,
        "foldTotal" to foldTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BatwingStats = BatwingStats()
    }
}
