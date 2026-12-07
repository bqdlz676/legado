package io.legado.app.core.host.ttssplit

/**
 * 分句统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数本包语义下恒为 0，保留字段位；
 * 非法数 = 上限非正 / 入参越界次数；硬截数 = 超长片段被迫按字符上限截断的次数；
 * 二次切分数 = 超长句按逗号顿号切开的片段数；占位数 = 空文本 / 空白文本次数；
 * 完成数 = 一次完整切句产出过片段的次数；顺延数本包恒为 0，保留字段位对齐各包契约。
 */
data class TtssplitStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val hardCutCount: Int = 0,
    val splitLongCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "hardCutCount" to hardCutCount,
        "splitLongCount" to splitLongCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TtssplitStats = TtssplitStats()
    }
}
