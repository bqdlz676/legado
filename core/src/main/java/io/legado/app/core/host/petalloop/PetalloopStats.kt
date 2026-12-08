package io.legado.app.core.host.petalloop

/**
 * 花边排花统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 总长或花距为零的空态次数；tailCount = 累计需收尾的排布次数；
 * flowerTotal = 累计排下的花朵数；lengthTotal = 累计参与排布的总长。
 */
data class PetalloopStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val tailCount: Int = 0,
    val flowerTotal: Int = 0,
    val lengthTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "tailCount" to tailCount,
        "flowerTotal" to flowerTotal,
        "lengthTotal" to lengthTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PetalloopStats = PetalloopStats()
    }
}
