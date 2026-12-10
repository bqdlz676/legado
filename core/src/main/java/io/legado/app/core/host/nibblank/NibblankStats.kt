package io.legado.app.core.host.nibblank

/**
 * 兜底入口累计统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 正常次数；emptyCount = 空杆/零径次数；
 * degradedCount = 极巨/极微次数；failedCount = 负毫/NaN 次数；emptyShaftCount…undersizeCount = 各兜底族次数。
 */
data class NibblankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val failedCount: Int = 0,
    val emptyShaftCount: Int = 0,
    val zeroDiameterCount: Int = 0,
    val negativeTipCount: Int = 0,
    val allNanCount: Int = 0,
    val oversizeCount: Int = 0,
    val undersizeCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "failedCount" to failedCount,
        "emptyShaftCount" to emptyShaftCount,
        "zeroDiameterCount" to zeroDiameterCount,
        "negativeTipCount" to negativeTipCount,
        "allNanCount" to allNanCount,
        "oversizeCount" to oversizeCount,
        "undersizeCount" to undersizeCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: NibblankStats = NibblankStats()
    }
}
