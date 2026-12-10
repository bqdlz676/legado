package io.legado.app.core.host.paperweightform

/**
 * 镇纸形制统计快照（只读累计，不参与形制判定）。
 *
 * 口径：eventTotal = Host 收到的每一条形制判定；readyCount = 形制成立次数；
 * invalidCount = 任一非法入参次数；nanCount = 含非数值次数；
 * areaInvalidCount / heightInvalidCount / densityInvalidCount = 单边参数越界次数；
 * zeroAreaCount = 有效受压面积为零次数；stableCount / unstableCount = 稳心成立与偏斜次数；
 * rank1Count … rank5Count = 落入各抗风等级的成立次数。
 */
data class PaperweightFormStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val invalidCount: Int = 0,
    val nanCount: Int = 0,
    val areaInvalidCount: Int = 0,
    val heightInvalidCount: Int = 0,
    val densityInvalidCount: Int = 0,
    val zeroAreaCount: Int = 0,
    val stableCount: Int = 0,
    val unstableCount: Int = 0,
    val rank1Count: Int = 0,
    val rank2Count: Int = 0,
    val rank3Count: Int = 0,
    val rank4Count: Int = 0,
    val rank5Count: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点，不改累计口径。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "invalidCount" to invalidCount,
        "nanCount" to nanCount,
        "areaInvalidCount" to areaInvalidCount,
        "heightInvalidCount" to heightInvalidCount,
        "densityInvalidCount" to densityInvalidCount,
        "zeroAreaCount" to zeroAreaCount,
        "stableCount" to stableCount,
        "unstableCount" to unstableCount,
        "rank1Count" to rank1Count,
        "rank2Count" to rank2Count,
        "rank3Count" to rank3Count,
        "rank4Count" to rank4Count,
        "rank5Count" to rank5Count,
    )

    /** 成立占比：总条数为零时返回零，避免空批次除零得到 NaN 占比。 */
    fun readyRatio(): Double = if (eventTotal == 0) 0.0 else readyCount.toDouble() / eventTotal

    /** 非法占比：口径与 readyRatio 一致，分母同为总条数，便于同屏对比。 */
    fun invalidRatio(): Double = if (eventTotal == 0) 0.0 else invalidCount.toDouble() / eventTotal

    /** 按抗风等级累加对应档计数；等级取值在模型内已限定 1–5，这里逐档落位。 */
    fun bumpRank(rank: Int): PaperweightFormStats = when (rank) {
        1 -> copy(rank1Count = rank1Count + 1)
        2 -> copy(rank2Count = rank2Count + 1)
        3 -> copy(rank3Count = rank3Count + 1)
        4 -> copy(rank4Count = rank4Count + 1)
        else -> copy(rank5Count = rank5Count + 1)
    }

    /** 按稳心结论累加；仅成立条目参与稳心分档，非法条目不计入稳心口径。 */
    fun bumpStable(stable: Boolean): PaperweightFormStats = if (stable) {
        copy(stableCount = stableCount + 1)
    } else {
        copy(unstableCount = unstableCount + 1)
    }

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PaperweightFormStats = PaperweightFormStats()
    }
}
