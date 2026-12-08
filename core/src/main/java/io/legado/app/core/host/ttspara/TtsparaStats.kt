package io.legado.app.core.host.ttspara

/**
 * 段落队列统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；非法数 = 语速非正 / 入参越界次数；
 * 占位数 = 空文本 / 空白段落次数；完成数 = 一次完整组装产出过段落的次数；
 * 降级数 = 无句末标点被迫收口的段落数；句段数 = 累计产出的句段总数；
 * 段落数 = 累计产出的段落总数；顺延数本包语义下恒为 0，保留字段位对齐各包契约。
 */
data class TtsparaStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
    val degradedCount: Int = 0,
    val sentenceCount: Int = 0,
    val paragraphCount: Int = 0,
    val deferredCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
        "degradedCount" to degradedCount,
        "sentenceCount" to sentenceCount,
        "paragraphCount" to paragraphCount,
        "deferredCount" to deferredCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TtsparaStats = TtsparaStats()
    }
}
