package io.legado.app.core.host.flingblank

/**
 * 空态判定宿主只读累计统计（计数不参与状态判定）。
 *
 * 口径：
 * - eventTotal：进入状态机的事件总数；
 * - invalidCount：参数非法 / 数据缺失 / 终端驳回的次数；
 * - blankCount：落入内容不足或速度为 0 空态的次数；
 * - readyCount：判定为正常态的次数；
 * - evaluateCount：完成有效判定的次数。
 */
data class FlingblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val blankCount: Int = 0,
    val readyCount: Int = 0,
    val evaluateCount: Int = 0,
) {

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "blankCount" to blankCount,
        "readyCount" to readyCount,
        "evaluateCount" to evaluateCount,
    )

    companion object {
        /** 空基线：五项计数全部归零。 */
        val Empty: FlingblankStats = FlingblankStats()
    }
}
