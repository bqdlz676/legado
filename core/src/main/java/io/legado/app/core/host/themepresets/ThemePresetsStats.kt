package io.legado.app.core.host.themepresets

/**
 * 主题预设统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 删除内置 / 删除不存在 / 超自定义上限 / 非法输入等被驳回的动作；
 * - 改名数 = 重名自定义预设被追加序号后缀的次数（判据②）；
 * - 对比不足数 = 应用了 RGB 差值之和低于下限的预设次数（判据④）。
 * 本包无独占 / 幂等支路，对应字段不设。
 */
data class ThemePresetsStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val renamedCount: Int = 0,
    val lowContrastCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "renamedCount" to renamedCount,
        "lowContrastCount" to lowContrastCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ThemePresetsStats = ThemePresetsStats()
    }
}
