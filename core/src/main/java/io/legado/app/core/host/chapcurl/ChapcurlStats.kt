package io.legado.app.core.host.chapcurl

/**
 * 章节卷曲过渡统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 画布维度非法次数；
 * clampedCount = 进度越界被夹紧次数；leftCount = 左卷取样次数；
 * rightCount = 右卷取样次数；edgeCount = 命中 0 或 1000 端点次数。
 */
data class ChapcurlStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val leftCount: Int = 0,
    val rightCount: Int = 0,
    val edgeCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "leftCount" to leftCount,
        "rightCount" to rightCount,
        "edgeCount" to edgeCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChapcurlStats = ChapcurlStats()
    }
}
