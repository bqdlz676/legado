package io.legado.app.core.host.volumetristate

/**
 * 喇叭三态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；被拒数 / 隐式关闭数 / 钳制数本包语义下恒为 0，
 * 保留字段位以对齐三包统计契约；非法数 = 持久化记录非法 / 缺失的次数；
 * 成功数 = 被接受并改了状态的切换 / 压制 / 恢复事件。
 */
data class VolumeTriStateStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val implicitOffCount: Int = 0,
    val clampedCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "implicitOffCount" to implicitOffCount,
        "clampedCount" to clampedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: VolumeTriStateStats = VolumeTriStateStats()
    }
}
