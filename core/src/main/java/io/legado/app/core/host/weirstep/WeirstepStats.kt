package io.legado.app.core.host.weirstep

/**
 * 归级批次台账：五阶各自计数加失败计数，另留阶序序列供看漂移。
 *
 * 为什么分阶计数：壳层要画水位阶位分布条，单看成功/失败总数看不出阶位漂移。
 * 为什么留序列：相邻两次落阶是否跨阶、跨了几阶，需要历史顺序才能算，
 * 只存各阶计数还原不出转移方向。
 */
data class WeirstepStats(
    val eventTotal: Int,
    val readyCount: Int,
    val invalidCount: Int,
    val countDry: Int,
    val countLow: Int,
    val countNormal: Int,
    val countHigh: Int,
    val countFlood: Int,
    val lastLevel: Double,
    val lastTier: Int,
    val sequence: List<Int>,
    val transitionCount: Int,
    val minTier: Int,
    val maxTier: Int,
) {
    companion object {
        /** 空台账哨兵；首事件前计数全零、序列为空。 */
        val Empty = WeirstepStats(0, 0, 0, 0, 0, 0, 0, 0, 0.0, -1, emptyList(), 0, -1, -1)
    }

    /** 成功落阶后按阶序累加；阶序越界回落到失败计数，不凭空加列。 */
    fun recordReady(tierIndex: Int, level: Double): WeirstepStats {
        val base = when (tierIndex) {
            0 -> copy(countDry = countDry + 1)
            1 -> copy(countLow = countLow + 1)
            2 -> copy(countNormal = countNormal + 1)
            3 -> copy(countHigh = countHigh + 1)
            4 -> copy(countFlood = countFlood + 1)
            else -> copy(invalidCount = invalidCount + 1)
        }
        val moved = lastTier >= 0 && tierIndex >= 0 && tierIndex != lastTier
        val nextMin = if (minTier < 0) tierIndex else minOf(minTier, tierIndex)
        val nextMax = if (maxTier < 0) tierIndex else maxOf(maxTier, tierIndex)
        return base.copy(
            eventTotal = eventTotal + 1,
            readyCount = readyCount + if (tierIndex in 0..4) 1 else 0,
            lastLevel = level,
            lastTier = tierIndex,
            sequence = sequence + tierIndex,
            transitionCount = transitionCount + if (moved) 1 else 0,
            minTier = nextMin,
            maxTier = nextMax,
        )
    }

    /** 记一次非法归级；水位原值仍记下，便于壳层回放定位。 */
    fun recordInvalid(level: Double): WeirstepStats = copy(
        eventTotal = eventTotal + 1,
        invalidCount = invalidCount + 1,
        lastLevel = level,
    )

    /** 某一阶占成功次数比例；无成功记录回 0.0。 */
    fun ratioOf(tierIndex: Int): Double {
        if (readyCount == 0) return 0.0
        val part = when (tierIndex) {
            0 -> countDry
            1 -> countLow
            2 -> countNormal
            3 -> countHigh
            4 -> countFlood
            else -> 0
        }
        return part.toDouble() / readyCount
    }

    /** 出现过的最高阶与最低阶之差；未落过阶回 0。 */
    val bandSpread: Int
        get() = if (minTier < 0 || maxTier < 0) 0 else maxTier - minTier

    /** 占比最高的阶序；无成功记录回 -1。 */
    val dominantTier: Int
        get() = listOf(countDry, countLow, countNormal, countHigh, countFlood)
            .let { counts -> if (readyCount == 0) -1 else counts.indexOf(counts.maxOrNull()) }
}
