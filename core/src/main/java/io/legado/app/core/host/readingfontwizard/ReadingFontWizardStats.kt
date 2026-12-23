package io.legado.app.core.host.readingfontwizard

/**
 * 字体向导统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 跳步 / 非法确认 / 首步回退；
 * 非法数 = 字重不在允许集合内回落默认字重；保留数 = 重选家族后既有字号字重被保留。
 * 本包无钳制 / 丢弃支路，故不设对应字段；字号钳到 [10, 32] 为静默归一，不计入 degraded。
 */
data class ReadingFontWizardStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val keptCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "keptCount" to keptCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingFontWizardStats = ReadingFontWizardStats()
    }
}
