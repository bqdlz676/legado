package io.legado.app.core.host.inlaycut

/**
 * 挖槽核对统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - eventTotal = Host 收到的每一次核对；
 * - readyCount = 两轴均在公差内的批次；
 * - degradedCount = 超公差需二次修边的批次；
 * - emptyCount = 嵌片宽或高为零的批次；
 * - failedCount = 尺寸或公差非法的批次；
 * - trimCount = 触发修边标记的批次，与 degradedCount 同口径计数；
 * - totalInterferenceW / totalInterferenceH = 各轴过盈量累计（带符号），供台账核对。
 */
data class InlaycutStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val trimCount: Int = 0,
    val totalInterferenceW: Int = 0,
    val totalInterferenceH: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "trimCount" to trimCount,
        "totalInterferenceW" to totalInterferenceW,
        "totalInterferenceH" to totalInterferenceH,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InlaycutStats = InlaycutStats()
    }
}
