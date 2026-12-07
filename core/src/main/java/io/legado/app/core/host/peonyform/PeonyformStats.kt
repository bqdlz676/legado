package io.legado.app.core.host.peonyform

/**
 * 瓣面排布统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 瓣数为零或花径非法的空态次数；innerCount = 累计判需内层次数；
 * countTotal = 累计参与排布的瓣数；angleTotal = 累计每瓣开角度数；diameterTotal = 累计花径像素。
 */
data class PeonyformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val innerCount: Int = 0,
    val countTotal: Int = 0,
    val angleTotal: Int = 0,
    val diameterTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "innerCount" to innerCount,
        "countTotal" to countTotal,
        "angleTotal" to angleTotal,
        "diameterTotal" to diameterTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PeonyformStats = PeonyformStats()
    }
}
