package io.legado.app.core.host.shortcutblank

/**
 * 空态判定统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；空态数 = 判为无自定义的次数；
 * 冲突空态数 = 判为全部冲突的次数；拒数 = 评估被拒收的次数；
 * 非法数 = 负计数 / 负时刻次数；顺延数、占位数本包恒为 0，
 * 保留字段位以对齐四包统计契约；完成数 = 常规非空态评估次数。
 */
data class ShortcutblankStats(
    val eventTotal: Int = 0,
    val emptyCount: Int = 0,
    val conflictCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "emptyCount" to emptyCount,
        "conflictCount" to conflictCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShortcutblankStats = ShortcutblankStats()
    }
}
