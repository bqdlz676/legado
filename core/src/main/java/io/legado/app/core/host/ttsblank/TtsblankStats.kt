package io.legado.app.core.host.ttsblank

/**
 * 朗读空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；非法数 = 上下文超长等非法入参次数；
 * 空文本数 / 语速非法数 / 无引擎数 = 三种空态各自命中次数；
 * 就绪数 = 前提齐备的评估次数；降级数 = 语速超出舒适带宽的次数；
 * 顺延数本包语义下恒为 0，保留字段位对齐各包契约。
 */
data class TtsblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyTextCount: Int = 0,
    val rateInvalidCount: Int = 0,
    val noEngineCount: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val deferredCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyTextCount" to emptyTextCount,
        "rateInvalidCount" to rateInvalidCount,
        "noEngineCount" to noEngineCount,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "deferredCount" to deferredCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TtsblankStats = TtsblankStats()
    }
}
