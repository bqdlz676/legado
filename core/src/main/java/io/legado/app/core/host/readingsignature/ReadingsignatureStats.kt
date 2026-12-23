package io.legado.app.core.host.readingsignature

/**
 * 页序签名统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；forwardCount = 判定为向后翻的次数；
 * backwardCount = 判定为向前翻的次数；crossChapterCount = 相邻两次访问跨章的次数；
 * cachedCount = 命中历史缓存页的次数；invalidCount = 下标越界、缓存未命中的次数；
 * rejectedCount 本包无拒收支路，恒 0。
 */
data class ReadingsignatureStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val forwardCount: Int = 0,
    val backwardCount: Int = 0,
    val crossChapterCount: Int = 0,
    val cachedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "forwardCount" to forwardCount,
        "backwardCount" to backwardCount,
        "crossChapterCount" to crossChapterCount,
        "cachedCount" to cachedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingsignatureStats = ReadingsignatureStats()
    }
}
