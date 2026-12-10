package io.legado.app.core.host.chipspotblank

/**
 * 镇纸兜底统计快照（只读累计，不参与兜底判定）。
 *
 * 口径：eventTotal = Host 收到的每一条兜底判定；readyCount = 正常入参次数；
 * emptyCount = 空镇纸次数；zeroAreaCount = 零底面积次数；
 * negativeHeightCount = 负高度次数；allNanCount = 全 NaN 次数；
 * oversizeCount = 极巨超上限次数；undersizeCount = 极微低于下限次数；
 * fatalCount = 须退回登记次数；invalidCount = 其余未收口非法次数。
 */
data class ChipspotBlankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val emptyCount: Int = 0,
    val zeroAreaCount: Int = 0,
    val negativeHeightCount: Int = 0,
    val allNanCount: Int = 0,
    val oversizeCount: Int = 0,
    val undersizeCount: Int = 0,
    val fatalCount: Int = 0,
    val recoveredFieldTotal: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点，不改累计口径。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "emptyCount" to emptyCount,
        "zeroAreaCount" to zeroAreaCount,
        "negativeHeightCount" to negativeHeightCount,
        "allNanCount" to allNanCount,
        "oversizeCount" to oversizeCount,
        "undersizeCount" to undersizeCount,
        "fatalCount" to fatalCount,
        "recoveredFieldTotal" to recoveredFieldTotal,
        "invalidCount" to invalidCount,
    )

    /** 兜底占比：除正常外的全部情形计入兜底；总条数为零时返回零，禁除零。 */
    fun fallbackRatio(): Double {
        if (eventTotal == 0) return 0.0
        return (eventTotal - readyCount).toDouble() / eventTotal
    }

    /** 致命退回占比：分母同为总条数，便于观察一批数据里须重测的比例。 */
    fun fatalRatio(): Double =
        if (eventTotal == 0) 0.0 else fatalCount.toDouble() / eventTotal

    /** 每条平均需夹取字段：总夹取字段除以总条数，分母为零返回零，禁除零。 */
    fun averageRecoveredFields(): Double =
        if (eventTotal == 0) 0.0 else recoveredFieldTotal.toDouble() / eventTotal

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChipspotBlankStats = ChipspotBlankStats()
    }
}
