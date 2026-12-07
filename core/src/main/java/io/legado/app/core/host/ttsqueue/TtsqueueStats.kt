package io.legado.app.core.host.ttsqueue

/**
 * 朗读队列统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数本包语义下恒为 0，保留字段位；
 * 非法数 = 条目标识 / 文本为空、章下标 / 偏移为负或标识重复次数；
 * 完成数 = 出队朗读完毕被下一条顶替的条目数；打断数 = 挂起当前条目次数；
 * 恢复数 = 从挂起条目回到朗读次数；钳制数、顺延数、占位数本包恒为 0，保留字段位对齐各包契约。
 */
data class TtsqueueStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
    val interruptedCount: Int = 0,
    val resumedCount: Int = 0,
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
        "interruptedCount" to interruptedCount,
        "resumedCount" to resumedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TtsqueueStats = TtsqueueStats()
    }
}
