package io.legado.app.core.host.needlestitchstep

/**
 * 运针分阶统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 成功落阶次数；
 * invalidCount = 负值/非数次数；nanCount = 含 NaN/无穷次数；
 * boundaryHitCount = 恰落边界次数；stage0..stage4 = 各阶命中次数，
 * 与 [NeedlestitchstepHost.STAGE_NAMES] 一一对应，观测侧按序号取名。
 */
data class NeedlestitchstepStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val invalidCount: Int = 0,
    val nanCount: Int = 0,
    val boundaryHitCount: Int = 0,
    val stage0Count: Int = 0,
    val stage1Count: Int = 0,
    val stage2Count: Int = 0,
    val stage3Count: Int = 0,
    val stage4Count: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "invalidCount" to invalidCount,
        "nanCount" to nanCount,
        "boundaryHitCount" to boundaryHitCount,
        "stage0Count" to stage0Count,
        "stage1Count" to stage1Count,
        "stage2Count" to stage2Count,
        "stage3Count" to stage3Count,
        "stage4Count" to stage4Count,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: NeedlestitchstepStats = NeedlestitchstepStats()
    }
}
