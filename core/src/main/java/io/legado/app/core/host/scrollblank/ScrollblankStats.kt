package io.legado.app.core.host.scrollblank

/**
 * 空态判定宿主只读累计统计（计数不参与状态判定）。
 *
 * 口径：
 * - eventTotal：进入状态机的事件总数；
 * - inspectCount：完成有效判定的次数；
 * - readyCount：判定为正常态的次数；
 * - degradedCount：落入已展超总长的次数；
 * - emptyCount：落入总长为零的次数；
 * - invalidCount：轴径非法 / 数据缺失 / 终端驳回的次数。
 */
data class ScrollblankStats(
    val eventTotal: Int = 0,
    val inspectCount: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "inspectCount" to inspectCount,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空基线：六项计数全部归零。 */
        val Empty: ScrollblankStats = ScrollblankStats()
    }
}
