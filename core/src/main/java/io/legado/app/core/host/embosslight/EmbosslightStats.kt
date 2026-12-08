package io.legado.app.core.host.embosslight

/**
 * 反光装配统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * clampedCount = 金属度被夹紧次数；bandCount = 落入反光带次数；
 * doubleCount = 需二次反光次数；plainCount = 非反光带低反光次数。
 */
data class EmbosslightStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val bandCount: Int = 0,
    val doubleCount: Int = 0,
    val plainCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "bandCount" to bandCount,
        "doubleCount" to doubleCount,
        "plainCount" to plainCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: EmbosslightStats = EmbosslightStats()
    }
}
