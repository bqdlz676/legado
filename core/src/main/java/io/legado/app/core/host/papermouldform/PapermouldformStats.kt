package io.legado.app.core.host.papermouldform

/**
 * 纸模形制统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 负值入参次数；
 * overSizeCount = 超上限次数；emptyCount = 三类零值合计；readyCount = 形制正常次数；
 * degradedCount = 截留偏低次数；widthZeroCount / stripZeroCount / meshZeroCount 分条计数；
 * lowRetentionCount = 触发加密帘目提示次数。
 */
data class PapermouldformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val overSizeCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val widthZeroCount: Int = 0,
    val stripZeroCount: Int = 0,
    val meshZeroCount: Int = 0,
    val lowRetentionCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "overSizeCount" to overSizeCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "widthZeroCount" to widthZeroCount,
        "stripZeroCount" to stripZeroCount,
        "meshZeroCount" to meshZeroCount,
        "lowRetentionCount" to lowRetentionCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PapermouldformStats = PapermouldformStats()
    }
}
