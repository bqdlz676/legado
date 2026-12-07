package io.legado.app.core.host.shortcutmap

/**
 * 按键映射统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；命中数 = 编码查到绑定的次数；
 * 未绑定数 = 编码查无绑定的次数；拒数 = 解绑查无此项的乱序次数；
 * 非法数 = 负键码 / 修饰位越界 / 空标识次数；顺延数、占位数本包恒为 0，
 * 保留字段位以对齐四包统计契约；完成数 = 成功绑定的次数。
 */
data class ShortcutmapStats(
    val eventTotal: Int = 0,
    val hitCount: Int = 0,
    val unboundCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "hitCount" to hitCount,
        "unboundCount" to unboundCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShortcutmapStats = ShortcutmapStats()
    }
}
