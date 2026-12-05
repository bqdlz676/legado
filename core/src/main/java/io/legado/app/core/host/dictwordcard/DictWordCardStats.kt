package io.legado.app.core.host.dictwordcard

/**
 * 词条卡片统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 无卡片触发收藏 / 展开；
 * 丢弃数 = 空白释义义项被过滤的条数；缺音标数 = 音标为 null 的载入次数；
 * 空操作数 = 义项 ≤2 时展开切换无效；重排数 = 载入时义项顺序按词性发生改变。
 */
data class DictWordCardStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val droppedCount: Int = 0,
    val nullPhoneticCount: Int = 0,
    val noopCount: Int = 0,
    val orderedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "droppedCount" to droppedCount,
        "nullPhoneticCount" to nullPhoneticCount,
        "noopCount" to noopCount,
        "orderedCount" to orderedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DictWordCardStats = DictWordCardStats()
    }
}
