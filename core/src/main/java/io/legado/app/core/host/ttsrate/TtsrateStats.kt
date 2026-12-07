package io.legado.app.core.host.ttsrate

/**
 * 语速换算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数本包语义下恒为 0，保留字段位；
 * 非法数 = 换算上下文上下界相等 / 倒置次数；夹紧数 = 档位越界被夹紧次数；
 * 完成数 = 一次换算落定倍率的次数；顺延数、占位数本包恒为 0，保留字段位对齐各包契约。
 */
data class TtsrateStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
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
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TtsrateStats = TtsrateStats()
    }
}
