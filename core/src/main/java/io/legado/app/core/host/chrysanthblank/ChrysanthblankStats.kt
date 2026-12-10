package io.legado.app.core.host.chrysanthblank

/**
 * 菊族空态兜底统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法入参次数；
 * emptyCount = 空骨架次数；singleCount = 单节点次数；zeroLenCount = 零长枝次数；
 * allNanCount = 坐标全 NaN 次数；tooDeepCount = 极深次数；tooShallowCount = 极浅次数；
 * readyCount = 骨架正常次数。
 */
data class ChrysanthblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val singleCount: Int = 0,
    val zeroLenCount: Int = 0,
    val allNanCount: Int = 0,
    val tooDeepCount: Int = 0,
    val tooShallowCount: Int = 0,
    val readyCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "singleCount" to singleCount,
        "zeroLenCount" to zeroLenCount,
        "allNanCount" to allNanCount,
        "tooDeepCount" to tooDeepCount,
        "tooShallowCount" to tooShallowCount,
        "readyCount" to readyCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChrysanthblankStats = ChrysanthblankStats()
    }
}
