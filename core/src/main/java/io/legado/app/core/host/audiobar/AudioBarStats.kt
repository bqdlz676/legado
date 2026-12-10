package io.legado.app.core.host.audiobar

/**
 * 配乐播放条统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数本包语义下恒为 0，保留字段位；
 * 非法数 = 非法段落名 / 参数次数；钳制数 = 进度越界被钳制次数；
 * 顺延数、占位数本包恒为 0，保留字段位以对齐三包统计契约；
 * 完成数 = 超时 / 无时长落终态并暂停的次数。
 */
data class AudioBarStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
) {

    /**
     * 只读快照：键名稳定，供后续接线观测打点。
     * 为什么转成 Map：内部计数不外露，接线侧按键取数期间不会被后续事件改动。
     */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AudioBarStats = AudioBarStats()
    }
}
