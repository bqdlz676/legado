package io.legado.app.core.host.audiochapter

/**
 * 章节切分统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 参数非法次数；
 * evenCount = 整除均分次数；remainderCount = 有余数前置修正次数；
 * survivorsCount = 当前切片章数；placeholderCount 本包恒为 0，保留字段位对齐契约。
 */
data class AudiochapterStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val evenCount: Int = 0,
    val remainderCount: Int = 0,
    val survivorsCount: Int = 0,
    val placeholderCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "evenCount" to evenCount,
        "remainderCount" to remainderCount,
        "survivorsCount" to survivorsCount,
        "placeholderCount" to placeholderCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AudiochapterStats = AudiochapterStats()
    }
}
