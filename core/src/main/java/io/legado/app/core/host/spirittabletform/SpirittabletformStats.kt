package io.legado.app.core.host.spirittabletform

/**
 * 庙室形制统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 形制正常落龛次数；
 * emptyCount = 空室待祔次数；invalidCount = 越界失败次数；
 * alcoveZeroCount = 龛位为零次数；nanCount = 度量 NaN 次数；
 * infCount = 度量无穷大次数；oversizeCount = 超极巨上限次数。
 * 为什么分账：空室是礼制常态（新庙未祔），失败是输入越界，二者不可合并到一个“异常”桶里。
 */
data class SpirittabletformStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val alcoveZeroCount: Int = 0,
    val nanCount: Int = 0,
    val infCount: Int = 0,
    val oversizeCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "alcoveZeroCount" to alcoveZeroCount,
        "nanCount" to nanCount,
        "infCount" to infCount,
        "oversizeCount" to oversizeCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SpirittabletformStats = SpirittabletformStats()
    }
}
