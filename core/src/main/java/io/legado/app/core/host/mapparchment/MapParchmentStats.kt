package io.legado.app.core.host.mapparchment

/**
 * 羊皮纸地图统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 非有限浮点 / 未知墨龄等非法输入；钳制数 = 暗角 / 缩放字段被边界钳回的次数；
 * 藏字数 = 缩放低于阈值自动隐藏地名标注的次数；忽略数 = 自动隐藏态下切换标注被挡回的次数；
 * 成功数 = 被接受并改了状态的事件。
 * 本包无去重 / 逐出支路，对应字段不设。
 */
data class MapParchmentStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val autoHiddenCount: Int = 0,
    val ignoredCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "autoHiddenCount" to autoHiddenCount,
        "ignoredCount" to ignoredCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MapParchmentStats = MapParchmentStats()
    }
}
