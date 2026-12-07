package io.legado.app.core.host.reliefdepthweight

/**
 * 双权重排序统计快照：最近一批条数、TopK 条数、方案名称、平均分与累计调用。
 *
 * Stats 为纯 data class，不手写 copy/equals/hashCode；
 * Empty 为全零初始态，方案名称为空串。
 */
data class ReliefdepthWeightStats(
    val pieceCount: Int,
    val topKSize: Int,
    val schemeLabel: String,
    val averageScore: Double,
    val rankCalls: Int,
    val invalidCalls: Int
) {

    /** 快照即自身。 */
    fun snapshot(): ReliefdepthWeightStats = this

    companion object {
        /** 初始空态：未做任何排序。 */
        val Empty = ReliefdepthWeightStats(0, 0, "", 0.0, 0, 0)
    }
}

/** 由 Host 当前状态拼装统计快照。 */
fun ReliefdepthWeightHost.toStats(): ReliefdepthWeightStats = ReliefdepthWeightStats(
    pieceCount = currentPieceCount(),
    topKSize = currentTopKSize(),
    schemeLabel = currentSchemeLabel(),
    averageScore = averageScore(),
    rankCalls = rankCallCount(),
    invalidCalls = invalidCallCount()
)
