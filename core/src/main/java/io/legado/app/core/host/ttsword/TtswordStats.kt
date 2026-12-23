package io.legado.app.core.host.ttsword

/**
 * 句内进度统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；非法数 = 句段区间非法次数；
 * 占位数 = 句段表为空 / 未载上下文即移动的次数；完成数 = 一次有效命中句段的次数；
 * 夹紧数 = 光标越界被回退到最近句段的次数；句段数 = 累计载入的句段总数；
 * 顺延数本包语义下恒为 0，保留字段位对齐各包契约。
 */
data class TtswordStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
    val clampedCount: Int = 0,
    val segmentCount: Int = 0,
    val deferredCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
        "clampedCount" to clampedCount,
        "segmentCount" to segmentCount,
        "deferredCount" to deferredCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TtswordStats = TtswordStats()
    }
}
