package io.legado.app.core.host.decklewash

/**
 * 水洗结果累计统计：四态计数，汇总累计色差、停洗命中数与建议次数。
 * 平均除法前先判零，全部字段整数。
 */
class WashStats {

    private var readyCount: Int = 0
    private var degradedCount: Int = 0
    private var emptyCount: Int = 0
    private var failedCount: Int = 0
    private var cumulativeTotal: Int = 0
    private var stopCount: Int = 0
    private var suggestedTotal: Int = 0

    fun record(state: WashState) {
        when (state) {
            is WashState.Ready -> {
                readyCount += 1
                cumulativeTotal += state.profile.cumulativeDiff
                suggestedTotal += state.profile.suggestedCount
                if (state.profile.needStop) {
                    stopCount += 1
                }
            }
            is WashState.Degraded -> {
                degradedCount += 1
                cumulativeTotal += state.profile.cumulativeDiff
                suggestedTotal += state.profile.suggestedCount
                if (state.profile.needStop) {
                    stopCount += 1
                }
            }
            WashState.Empty -> emptyCount += 1
            is WashState.Failed -> failedCount += 1
        }
    }

    fun readyCount(): Int = readyCount

    fun degradedCount(): Int = degradedCount

    fun emptyCount(): Int = emptyCount

    fun failedCount(): Int = failedCount

    fun stopCount(): Int = stopCount

    fun cumulativeTotal(): Int = cumulativeTotal

    fun suggestedTotal(): Int = suggestedTotal

    fun profiledCount(): Int = readyCount + degradedCount

    fun averageCumulative(): Int {
        val profiled = profiledCount()
        return if (profiled > 0) cumulativeTotal / profiled else 0
    }

    fun snapshot(): WashStatsSnapshot = WashStatsSnapshot(
        ready = readyCount,
        degraded = degradedCount,
        empty = emptyCount,
        failed = failedCount,
        stop = stopCount,
        cumulativeTotal = cumulativeTotal,
        suggestedTotal = suggestedTotal,
        averageCumulative = averageCumulative()
    )
}

data class WashStatsSnapshot(
    val ready: Int,
    val degraded: Int,
    val empty: Int,
    val failed: Int,
    val stop: Int,
    val cumulativeTotal: Int,
    val suggestedTotal: Int,
    val averageCumulative: Int
)
