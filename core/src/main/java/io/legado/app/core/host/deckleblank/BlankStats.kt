package io.legado.app.core.host.deckleblank

/**
 * 空态归类结果累计统计：按四态与空态种类分别计数。
 * 全部字段整数，不做平台依赖。
 */
class BlankStats {

    private var readyCount: Int = 0
    private var degradedCount: Int = 0
    private var emptyCount: Int = 0
    private var failedCount: Int = 0
    private var depthZeroCount: Int = 0
    private var pageIllegalCount: Int = 0
    private var roughnessZeroCount: Int = 0

    fun record(state: BlankState) {
        when (state) {
            is BlankState.Ready -> readyCount += 1
            is BlankState.Degraded -> degradedCount += 1
            is BlankState.Empty -> {
                emptyCount += 1
                when (state.profile.kind) {
                    BlankKind.DEPTH_ZERO -> depthZeroCount += 1
                    BlankKind.PAGE_HEIGHT_ILLEGAL -> pageIllegalCount += 1
                    BlankKind.ROUGHNESS_ZERO -> roughnessZeroCount += 1
                    BlankKind.NORMAL -> Unit
                }
            }
            is BlankState.Failed -> failedCount += 1
        }
    }

    fun readyCount(): Int = readyCount

    fun degradedCount(): Int = degradedCount

    fun emptyCount(): Int = emptyCount

    fun failedCount(): Int = failedCount

    fun depthZeroCount(): Int = depthZeroCount

    fun pageIllegalCount(): Int = pageIllegalCount

    fun roughnessZeroCount(): Int = roughnessZeroCount

    fun emptyKindTotal(): Int = depthZeroCount + pageIllegalCount + roughnessZeroCount

    fun snapshot(): BlankStatsSnapshot = BlankStatsSnapshot(
        ready = readyCount,
        degraded = degradedCount,
        empty = emptyCount,
        failed = failedCount,
        depthZero = depthZeroCount,
        pageIllegal = pageIllegalCount,
        roughnessZero = roughnessZeroCount
    )
}

data class BlankStatsSnapshot(
    val ready: Int,
    val degraded: Int,
    val empty: Int,
    val failed: Int,
    val depthZero: Int,
    val pageIllegal: Int,
    val roughnessZero: Int
)
