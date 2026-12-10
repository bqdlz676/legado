package io.legado.app.core.host.boltstep

/**
 * 落阶统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * readyCount = 成功落阶次数；woodCount / brassCount / ironCount / hiddenCount / multiCount
 * 分别为落木闩、铜簧、铁簧、暗簧、多重的次数。
 */
data class BoltstepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val readyCount: Int = 0,
    val woodCount: Int = 0,
    val brassCount: Int = 0,
    val ironCount: Int = 0,
    val hiddenCount: Int = 0,
    val multiCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "readyCount" to readyCount,
        "woodCount" to woodCount,
        "brassCount" to brassCount,
        "ironCount" to ironCount,
        "hiddenCount" to hiddenCount,
        "multiCount" to multiCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BoltstepStats = BoltstepStats()
    }
}
