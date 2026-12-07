package io.legado.app.core.host.knotweedblank

/**
 * 蓼穗纹空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 无空态次数；
 * degradedCount = 本宽为零次数；emptyCount = 穗长或粒数为零次数；failedCount = 非法次数；
 * zeroLengthCount = 穗长为零次数；zeroGrainCount = 粒数为零次数；illegalPanelCount = 本宽为负次数。
 */
data class KnotweedblankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val zeroLengthCount: Int = 0,
    val zeroGrainCount: Int = 0,
    val illegalPanelCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "zeroLengthCount" to zeroLengthCount,
        "zeroGrainCount" to zeroGrainCount,
        "illegalPanelCount" to illegalPanelCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: KnotweedblankStats = KnotweedblankStats()
    }
}
