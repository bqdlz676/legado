package io.legado.app.core.host.ancestralhallstep

/**
 * 昭穆班位统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 五阶内落阶次数；
 * outerCount = 超出二穆外延次数；invalidCount = 非法入参次数；
 * 各阶分项计数供昭穆班位列班核对；zhaoCount / muCount 分账昭穆两班人数。
 * 为什么分账：太祖居中不计昭穆，单列一档，避免把中室混入昭班或穆班。
 */
data class AncestralhallstepStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val outerCount: Int = 0,
    val invalidCount: Int = 0,
    val taiZuCount: Int = 0,
    val zhaoYiCount: Int = 0,
    val muYiCount: Int = 0,
    val zhaoErCount: Int = 0,
    val muErCount: Int = 0,
    val zhaoCount: Int = 0,
    val muCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "outerCount" to outerCount,
        "invalidCount" to invalidCount,
        "taiZuCount" to taiZuCount,
        "zhaoYiCount" to zhaoYiCount,
        "muYiCount" to muYiCount,
        "zhaoErCount" to zhaoErCount,
        "muErCount" to muErCount,
        "zhaoCount" to zhaoCount,
        "muCount" to muCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AncestralhallstepStats = AncestralhallstepStats()
    }
}
