package io.legado.app.core.host.deckleedge

/**
 * 毛边计算结果累计统计：按四态计数，并汇总采样点数、波峰间距与限深命中数。
 * 内部计数全部为整数，平均除法前先判零。
 */
class EdgeStats {

    private var readyCount: Int = 0
    private var degradedCount: Int = 0
    private var emptyCount: Int = 0
    private var failedCount: Int = 0
    private var samplePointTotal: Int = 0
    private var spacingTotal: Int = 0
    private var limitedCount: Int = 0

    fun record(state: EdgeState) {
        when (state) {
            is EdgeState.Ready -> {
                readyCount += 1
                samplePointTotal += state.profile.samplePoints
                spacingTotal += state.profile.peakSpacing
                if (state.profile.limitNeeded) {
                    limitedCount += 1
                }
            }
            is EdgeState.Degraded -> {
                degradedCount += 1
                samplePointTotal += state.profile.samplePoints
                spacingTotal += state.profile.peakSpacing
                if (state.profile.limitNeeded) {
                    limitedCount += 1
                }
            }
            EdgeState.Empty -> emptyCount += 1
            is EdgeState.Failed -> failedCount += 1
        }
    }

    fun readyCount(): Int = readyCount

    fun degradedCount(): Int = degradedCount

    fun emptyCount(): Int = emptyCount

    fun failedCount(): Int = failedCount

    fun limitedCount(): Int = limitedCount

    fun samplePointTotal(): Int = samplePointTotal

    fun spacingTotal(): Int = spacingTotal

    fun profiledCount(): Int = readyCount + degradedCount

    fun averageSpacing(): Int {
        val profiled = profiledCount()
        return if (profiled > 0) spacingTotal / profiled else 0
    }

    fun averageSamplePoints(): Int {
        val profiled = profiledCount()
        return if (profiled > 0) samplePointTotal / profiled else 0
    }

    fun snapshot(): EdgeStatsSnapshot = EdgeStatsSnapshot(
        ready = readyCount,
        degraded = degradedCount,
        empty = emptyCount,
        failed = failedCount,
        limited = limitedCount,
        samplePointTotal = samplePointTotal,
        spacingTotal = spacingTotal,
        averageSpacing = averageSpacing(),
        averageSamplePoints = averageSamplePoints()
    )
}

data class EdgeStatsSnapshot(
    val ready: Int,
    val degraded: Int,
    val empty: Int,
    val failed: Int,
    val limited: Int,
    val samplePointTotal: Int,
    val spacingTotal: Int,
    val averageSpacing: Int,
    val averageSamplePoints: Int
)
