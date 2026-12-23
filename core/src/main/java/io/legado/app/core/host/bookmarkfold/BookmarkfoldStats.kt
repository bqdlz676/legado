package io.legado.app.core.host.bookmarkfold

/**
 * 书签折叠统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法记录被丢弃的条数；
 * foldedGroupCount = 吸收了 ≥2 条原始书签的组数；absorbedCount = 被并入他组的书签条数；
 * groupCount = 折叠后剩余的书签组总数。
 */
data class BookmarkfoldStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val foldedGroupCount: Int = 0,
    val absorbedCount: Int = 0,
    val groupCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "foldedGroupCount" to foldedGroupCount,
        "absorbedCount" to absorbedCount,
        "groupCount" to groupCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BookmarkfoldStats = BookmarkfoldStats()
    }
}
