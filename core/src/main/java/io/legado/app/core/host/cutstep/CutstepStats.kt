package io.legado.app.core.host.cutstep

/**
 * 阶梯切档统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 页数或档数为零的空态次数；shallowCount = 累计浅档档数；
 * tierTotal = 累计切出的档数；pageTotal = 累计参与切档的页数。
 */
data class CutstepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val shallowCount: Int = 0,
    val tierTotal: Int = 0,
    val pageTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "shallowCount" to shallowCount,
        "tierTotal" to tierTotal,
        "pageTotal" to pageTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CutstepStats = CutstepStats()
    }
}
