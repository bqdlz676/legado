package io.legado.app.core.host.ttsseek

/**
 * 点按跳转统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；非法数 = 区间非法 / 下标为负次数；
 * 占位数 = 区间表为空 / 未载上下文即跳转的次数；完成数 = 一次有效命中区间的次数；
 * 回退数 = 偏移越界被回退到最近有效位置的次数；区间数 = 累计载入的区间总数；
 * 顺延数本包语义下恒为 0，保留字段位对齐各包契约。
 */
data class TtsseekStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
    val fallbackCount: Int = 0,
    val rangeCount: Int = 0,
    val deferredCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
        "fallbackCount" to fallbackCount,
        "rangeCount" to rangeCount,
        "deferredCount" to deferredCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TtsseekStats = TtsseekStats()
    }
}
