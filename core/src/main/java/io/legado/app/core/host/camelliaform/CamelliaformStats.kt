package io.legado.app.core.host.camelliaform

/**
 * 山茶纹花形统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 采样为空次数；readyCount = 对称归并正常次数；degradedCount = 单瓣 / 弱对称次数；
 * singleCount = 单瓣次数；symmetricCount = 判出对称轴的次数。
 */
data class CamelliaformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val singleCount: Int = 0,
    val symmetricCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "singleCount" to singleCount,
        "symmetricCount" to symmetricCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CamelliaformStats = CamelliaformStats()
    }
}
