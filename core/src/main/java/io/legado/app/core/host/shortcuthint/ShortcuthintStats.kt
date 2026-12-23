package io.legado.app.core.host.shortcuthint

/**
 * 提示文案统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；截断数 = 文案被上限截断的次数；
 * 渲染数 = 成功出文案的次数；拒数 = 无绑定可渲染之类的拒收次数；
 * 非法数 = 负编码 / 上限不足 / 负时刻 / 空白分隔符次数；
 * 顺延数、占位数本包恒为 0，保留字段位以对齐四包统计契约；
 * 完成数 = 分隔符配置生效的次数。
 */
data class ShortcuthintStats(
    val eventTotal: Int = 0,
    val truncatedCount: Int = 0,
    val renderCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "truncatedCount" to truncatedCount,
        "renderCount" to renderCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShortcuthintStats = ShortcuthintStats()
    }
}
