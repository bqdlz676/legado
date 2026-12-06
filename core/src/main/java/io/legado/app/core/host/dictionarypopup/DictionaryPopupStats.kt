package io.legado.app.core.host.dictionarypopup

/**
 * 词典弹窗统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空词查询；去重数 = 同词加载中重复 Query
 * 未重发；丢弃数 = 结果词与当前查询词不符的 stale 结果；缓存命中数 = 本地缓存直接就绪。
 * 空序列记 [Empty]，不除零。
 */
data class DictionaryPopupStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val dedupCount: Int = 0,
    val staleCount: Int = 0,
    val cachedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "dedupCount" to dedupCount,
        "staleCount" to staleCount,
        "cachedCount" to cachedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DictionaryPopupStats = DictionaryPopupStats()
    }
}
