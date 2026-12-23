package io.legado.app.core.host.shortcutconflict

/**
 * 冲突检测统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；冲突数 = 扫描出的冲突对总数；
 * 清净数 = 扫描无冲突的次数；拒数 = 移除查无此项的乱序次数；
 * 非法数 = 负编码 / 空标识 / 负时刻次数；顺延数、占位数本包恒为 0，
 * 保留字段位以对齐四包统计契约；完成数 = 成功登记绑定的次数。
 */
data class ShortcutconflictStats(
    val eventTotal: Int = 0,
    val conflictCount: Int = 0,
    val clearCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "conflictCount" to conflictCount,
        "clearCount" to clearCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShortcutconflictStats = ShortcutconflictStats()
    }
}
