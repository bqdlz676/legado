package io.legado.app.core.host.readerchrome

/**
 * 阅读页栏位显隐统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 压制期内被拒收的显隐动作；
 * 非法数 = 非法排期参数；钳制数本包语义下恒为 0，保留字段位以对齐三包统计契约；
 * 顺延数 = 距上次交互过近、未重复计时的排期；占位数本包恒为 0；
 * 自动隐藏数 = 心跳到点触发的自动隐藏；压制拦截数 = 被压制拒收的事件条数。
 */
data class ReaderChromeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val autoHiddenCount: Int = 0,
    val suppressedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "autoHiddenCount" to autoHiddenCount,
        "suppressedCount" to suppressedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReaderChromeStats = ReaderChromeStats()
    }
}
