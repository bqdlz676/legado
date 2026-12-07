package io.legado.app.core.host.whistlerank

/** 排序批次汇总：平均分、榜首分与两段占比均值。 */
data class RankSummary(
    val schemeName: String,
    val validCount: Int,
    val invalidCount: Int,
    val avgScore: Double,
    val topScore: Double,
    val avgHoleShare: Double,
    val avgWallShare: Double
)

/** 两套方案对照结果：榜首分差与同名件名次差列表。 */
data class SchemeCompare(
    val topScoreGap: Double,
    val rankDeltas: List<Pair<String, Int>>
)

/**
 * 排序统计主机。
 * 为什么独立成层：排序口径在 Host，二次对照（方案差异、占比离散度）在 Stats，
 * 避免排序函数背上汇总分支，也便于分别测试。
 */
class WhistleRankStats {

    /** 汇总单方案结果；空批次各数值落零。 */
    fun summarize(result: RankResult): RankSummary {
        val rows = result.rows
        val scores = rows.map { it.totalScore }
        val holeShares = rows.map { it.holeShare }
        val wallShares = rows.map { it.wallShare }
        return RankSummary(
            schemeName = result.schemeName,
            validCount = rows.size,
            invalidCount = result.invalidIds.size,
            avgScore = average(scores),
            topScore = if (rows.isEmpty()) 0.0 else rows.first().totalScore,
            avgHoleShare = average(holeShares),
            avgWallShare = average(wallShares)
        )
    }

    /**
     * 两方案榜首分差：取绝对值；任一方案无合法件则记零。
     * 适用条件：上层观察换权重后榜首拉开多少，不区分方向。
     */
    fun topScoreGap(left: RankResult, right: RankResult): Double {
        if (left.rows.isEmpty() || right.rows.isEmpty()) {
            return 0.0
        }
        val gap = left.rows.first().totalScore - right.rows.first().totalScore
        return if (gap < 0.0) -gap else gap
    }

    /**
     * 同名件名次差：左榜名次减右榜名次；只出现在一侧的件不参与对照。
     * 名次差为正表示在左榜排得更靠后，便于定位权重敏感件。
     */
    fun compareSchemes(left: RankResult, right: RankResult): SchemeCompare {
        val leftRank = left.rows.associate { it.id to it.rank }
        val rightRank = right.rows.associate { it.id to it.rank }
        val deltas = leftRank.keys.filter { rightRank.containsKey(it) }.map { id ->
            id to (leftRank.getValue(id) - rightRank.getValue(id))
        }.sortedBy { it.first }
        return SchemeCompare(
            topScoreGap = topScoreGap(left, right),
            rankDeltas = deltas
        )
    }

    /** 孔段占比离散度：最大占比减最小占比；单行或空表记零。 */
    fun holeShareSpread(rows: List<RankRow>): Double {
        if (rows.size <= 1) {
            return 0.0
        }
        val shares = rows.map { it.holeShare }
        return (shares.maxOrNull() ?: 0.0) - (shares.minOrNull() ?: 0.0)
    }

    /** 分数极值：最低分与最高分；空表返回零分对。 */
    fun scoreExtremes(rows: List<RankRow>): Pair<Double, Double> {
        if (rows.isEmpty()) {
            return Pair(0.0, 0.0)
        }
        val scores = rows.map { it.totalScore }
        return Pair(scores.minOrNull() ?: 0.0, scores.maxOrNull() ?: 0.0)
    }

    /** 中位总分：偶数件取中间两项均值；空表返回零。 */
    fun medianScore(rows: List<RankRow>): Double {
        if (rows.isEmpty()) {
            return 0.0
        }
        val sorted = rows.map { it.totalScore }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /**
     * 主导段判定：孔段分高报音孔段，壁段分高报壁厚段，持平报均衡。
     * 容差 1e-9，避免浮点尾差把持平误判成某一段主导。
     */
    fun dominantSegment(row: RankRow): String {
        val delta = row.holeSegment - row.wallSegment
        return when {
            delta > 1e-9 -> "音孔段"
            delta < -1e-9 -> "壁厚段"
            else -> "均衡"
        }
    }

    /** 孔段加权分均值；空表返回零。 */
    fun averageHoleSegment(rows: List<RankRow>): Double {
        if (rows.isEmpty()) {
            return 0.0
        }
        return rows.map { it.holeSegment }.sum() / rows.size.toDouble()
    }

    /** 壁段加权分均值；空表返回零。 */
    fun averageWallSegment(rows: List<RankRow>): Double {
        if (rows.isEmpty()) {
            return 0.0
        }
        return rows.map { it.wallSegment }.sum() / rows.size.toDouble()
    }

    /** 平均值：空序列返回零，不除零。 */
    private fun average(values: List<Double>): Double {
        if (values.isEmpty()) {
            return 0.0
        }
        return values.sum() / values.size.toDouble()
    }
}
