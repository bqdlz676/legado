package io.legado.app.core.host.pressboardblank

/**
 * 纸模兜底统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 正常值直通次数；
 * fallbackCount = 六种兜底合计；emptyMoldCount / zeroStripCount / negMeshCount /
 * allNanCount / overMaxCount / underMinCount 分因计数。
 */
data class PressboardblankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val fallbackCount: Int = 0,
    val emptyMoldCount: Int = 0,
    val zeroStripCount: Int = 0,
    val negMeshCount: Int = 0,
    val allNanCount: Int = 0,
    val overMaxCount: Int = 0,
    val underMinCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "fallbackCount" to fallbackCount,
        "emptyMoldCount" to emptyMoldCount,
        "zeroStripCount" to zeroStripCount,
        "negMeshCount" to negMeshCount,
        "allNanCount" to allNanCount,
        "overMaxCount" to overMaxCount,
        "underMinCount" to underMinCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PressboardblankStats = PressboardblankStats()
    }
}
