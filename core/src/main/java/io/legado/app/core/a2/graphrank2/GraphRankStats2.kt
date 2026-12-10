package io.legado.app.core.a2.graphrank2

/**
 * 图打分统计画像（统计画像件）。
 *
 * 单次回执是即时结论，画像是跨轮累计回显；累计放 [Recorder]，快照拷出后外部拿不到
 * 可变状态。纯数据、不可变。
 */
data class GraphRankStats2(
    val rounds: Int,
    val nodeCount: Int,
    val edgeCount: Int,
    val danglingCount: Int,
    val convergedCount: Int,
    val invalidCount: Int,
    val avgScore: Double,
    val totalRank: Double,
) {

    companion object {

        /** 空基线：各桶归零、均分与总分 0。 */
        val Empty: GraphRankStats2 = GraphRankStats2(0, 0, 0, 0, 0, 0, 0.0, 0.0)

        /**
         * 由累加器装快照；无节点时均分交归零口径，堵住除零。
         *
         * @param scoreSum 节点得分累计和；均分 = 分数和 / 节点数。
         */
        fun snapshot(
            rounds: Int,
            nodeCount: Int,
            edgeCount: Int,
            danglingCount: Int,
            convergedCount: Int,
            invalidCount: Int,
            scoreSum: Double,
        ): GraphRankStats2 {
            val avgScore = if (nodeCount > 0) scoreSum / nodeCount else 0.0
            return GraphRankStats2(
                rounds = rounds,
                nodeCount = nodeCount,
                edgeCount = edgeCount,
                danglingCount = danglingCount,
                convergedCount = convergedCount,
                invalidCount = invalidCount,
                avgScore = avgScore,
                totalRank = scoreSum,
            )
        }
    }
}

/**
 * 图打分累计记录器：逐轮吃打分回执，就地递增后取快照冻结一帧。实例独立累计，避免串账。
 */
class GraphRankStats2Recorder {

    private var rounds = 0
    private var nodeCount = 0
    private var edgeCount = 0
    private var danglingCount = 0
    private var convergedCount = 0
    private var invalidCount = 0
    private var scoreSum = 0.0

    /** 记一轮图打分回执：累计节点 / 悬空 / 收敛与得分和。 */
    fun record(result: RankResult, edgeCount: Int) {
        rounds += 1
        nodeCount += result.ranks.size
        this.edgeCount += edgeCount
        danglingCount += result.danglingCount
        if (result.converged) convergedCount += 1
        if (result.invalid) invalidCount += 1
        scoreSum += result.ranks.sumOf { it.score }
    }

    /** 复制当前计数为只读快照；无记录时交归零口径。 */
    fun snapshot(): GraphRankStats2 {
        if (rounds == 0) return GraphRankStats2.Empty
        return GraphRankStats2.snapshot(
            rounds = rounds,
            nodeCount = nodeCount,
            edgeCount = edgeCount,
            danglingCount = danglingCount,
            convergedCount = convergedCount,
            invalidCount = invalidCount,
            scoreSum = scoreSum,
        )
    }
}
