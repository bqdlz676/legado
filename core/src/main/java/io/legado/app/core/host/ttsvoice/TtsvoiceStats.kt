package io.legado.app.core.host.ttsvoice

/**
 * 音色匹配统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数本包语义下恒为 0，保留字段位；
 * 非法数 = 语种 / 性别偏好为空次数；回退数 = 缺档回退到默认音色次数；
 * 完成数 = 一次匹配落定具体音色的次数；钳制数、顺延数、占位数本包恒为 0，保留字段位对齐各包契约。
 */
data class TtsvoiceStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
    val fallbackCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
        "fallbackCount" to fallbackCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TtsvoiceStats = TtsvoiceStats()
    }
}
