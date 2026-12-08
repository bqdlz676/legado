package io.legado.app.core.host.weftweight

/**
 * 排序统计：计数四类状态、最近方案与更新时间。
 * 为什么用 data class：字段都是可序列化的量度，自动生成 equals/hashCode 便于快照对照；
 * 禁手写 copy/equals/hashCode，避免和自动实现打架。
 */
data class WeftWeightStats(
    val callCount: Int,
    val rankedCount: Int,
    val degradedCount: Int,
    val failedCount: Int,
    val emptyCount: Int,
    val lastScheme: String,
    val topCandidateId: String,
    val totalCandidates: Int,
    val lastUpdateMs: Long
) {

    /** 汇总快照：对外只暴露一份不可变计数。 */
    fun snapshot(): WeftWeightStats = this

    /**
     * 按新状态累加计数；Ready/Degraded 态顺带记录所用方案，便于回看最近一次选型口径。
     * 适用条件：每次 rank 只调一次，计数单调增长；复位另走 Empty 基线。
     */
    fun record(state: WeftWeightState, nowMs: Long): WeftWeightStats {
        val ranked = if (state is WeftWeightState.Ready) rankedCount + 1 else rankedCount
        val degraded = if (state is WeftWeightState.Degraded) degradedCount + 1 else degradedCount
        val failed = if (state is WeftWeightState.Failed) failedCount + 1 else failedCount
        val empty = if (state is WeftWeightState.Empty) emptyCount + 1 else emptyCount
        val scheme = when (state) {
            is WeftWeightState.Ready -> state.result.scheme.label
            is WeftWeightState.Degraded -> state.result?.scheme?.label ?: lastScheme
            else -> lastScheme
        }
        // 榜首候选只在 Ready 且 TopK 非空时刷新；空排名不覆盖旧榜首口径。
        val topId = when (state) {
            is WeftWeightState.Ready -> state.result.topK.firstOrNull()?.id ?: topCandidateId
            else -> topCandidateId
        }
        // 参与排序的候选总数：取全量排名长度，Failed/Empty 不刷新该口径。
        val candidateTotal = when (state) {
            is WeftWeightState.Ready -> state.result.ranking.size
            is WeftWeightState.Degraded -> state.result?.ranking?.size ?: totalCandidates
            else -> totalCandidates
        }
        return copy(
            callCount = callCount + 1,
            rankedCount = ranked,
            degradedCount = degraded,
            failedCount = failed,
            emptyCount = empty,
            lastScheme = scheme,
            topCandidateId = topId,
            totalCandidates = candidateTotal,
            lastUpdateMs = nowMs
        )
    }

    /** 带更新时间的副本：复位后用入参时间戳刷新，不读系统钟。 */
    fun withUpdate(nowMs: Long): WeftWeightStats = copy(lastUpdateMs = nowMs)

    companion object {
        /** 空态基线：全零计数，方案占位为空串。 */
        val Empty = WeftWeightStats(
            callCount = 0,
            rankedCount = 0,
            degradedCount = 0,
            failedCount = 0,
            emptyCount = 0,
            lastScheme = "",
            topCandidateId = "",
            totalCandidates = 0,
            lastUpdateMs = 0L
        )
    }
}
