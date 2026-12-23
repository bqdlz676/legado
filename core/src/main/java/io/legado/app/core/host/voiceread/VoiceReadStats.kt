package io.legado.app.core.host.voiceread

/**
 * 朗读状态机统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 暂停相位下被丢弃的句完成上报；
 * 非法数 = 起播句序越界 / 章节句数负值；钳制数 = 语速 / 音调越界被钳制次数；
 * 逐出数、覆盖数本包恒为 0，保留字段位以对齐三包统计契约；
 * 完成数 = 播完末句自动回空闲的次数；缓冲恢复数 = 缓冲相位恢复朗读的次数。
 */
data class VoiceReadStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val evictedCount: Int = 0,
    val overwriteCount: Int = 0,
    val finishedCount: Int = 0,
    val bufferedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "evictedCount" to evictedCount,
        "overwriteCount" to overwriteCount,
        "finishedCount" to finishedCount,
        "bufferedCount" to bufferedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: VoiceReadStats = VoiceReadStats()
    }
}
