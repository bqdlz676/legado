package io.legado.app.core.host.decklerough

/**
 * 粗糙度结果累计统计：四态计数，汇总起毛条数、露纤维命中数与手感值。
 * 平均除法前先判零，全部字段整数。
 */
class RoughStats {

    private var readyCount: Int = 0
    private var degradedCount: Int = 0
    private var emptyCount: Int = 0
    private var failedCount: Int = 0
    private var threadTotal: Int = 0
    private var exposedCount: Int = 0
    private var handfeelTotal: Int = 0

    fun record(state: RoughState) {
        when (state) {
            is RoughState.Ready -> {
                readyCount += 1
                threadTotal += state.profile.fuzzThreads
                handfeelTotal += state.profile.handfeel
                if (state.profile.fiberExposed) {
                    exposedCount += 1
                }
            }
            is RoughState.Degraded -> {
                degradedCount += 1
                threadTotal += state.profile.fuzzThreads
                handfeelTotal += state.profile.handfeel
                if (state.profile.fiberExposed) {
                    exposedCount += 1
                }
            }
            RoughState.Empty -> emptyCount += 1
            is RoughState.Failed -> failedCount += 1
        }
    }

    fun readyCount(): Int = readyCount

    fun degradedCount(): Int = degradedCount

    fun emptyCount(): Int = emptyCount

    fun failedCount(): Int = failedCount

    fun exposedCount(): Int = exposedCount

    fun threadTotal(): Int = threadTotal

    fun handfeelTotal(): Int = handfeelTotal

    fun profiledCount(): Int = readyCount + degradedCount

    fun averageThreads(): Int {
        val profiled = profiledCount()
        return if (profiled > 0) threadTotal / profiled else 0
    }

    fun averageHandfeel(): Int {
        val profiled = profiledCount()
        return if (profiled > 0) handfeelTotal / profiled else 0
    }

    fun snapshot(): RoughStatsSnapshot = RoughStatsSnapshot(
        ready = readyCount,
        degraded = degradedCount,
        empty = emptyCount,
        failed = failedCount,
        exposed = exposedCount,
        threadTotal = threadTotal,
        handfeelTotal = handfeelTotal,
        averageThreads = averageThreads(),
        averageHandfeel = averageHandfeel()
    )
}

data class RoughStatsSnapshot(
    val ready: Int,
    val degraded: Int,
    val empty: Int,
    val failed: Int,
    val exposed: Int,
    val threadTotal: Int,
    val handfeelTotal: Int,
    val averageThreads: Int,
    val averageHandfeel: Int
)
