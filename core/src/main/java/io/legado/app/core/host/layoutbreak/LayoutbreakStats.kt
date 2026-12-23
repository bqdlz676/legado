package io.legado.app.core.host.layoutbreak

/**
 * 断行计算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；planCount = 完成的断行规划次数；
 * segmentCount = 累计落行数；headAdjust = 行首禁标点调整次数；tailAdjust = 行尾禁开括号调整次数；
 * oversizeCount = 单字超宽被迫断行次数；invalidCount = 参数非法次数。
 */
data class LayoutbreakStats(
    val eventTotal: Int = 0,
    val planCount: Int = 0,
    val segmentCount: Int = 0,
    val headAdjust: Int = 0,
    val tailAdjust: Int = 0,
    val oversizeCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "planCount" to planCount,
        "segmentCount" to segmentCount,
        "headAdjust" to headAdjust,
        "tailAdjust" to tailAdjust,
        "oversizeCount" to oversizeCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LayoutbreakStats = LayoutbreakStats()
    }
}
