package io.legado.app.core.host.plumbdropweight

/**
 * 排序批次汇总：TopK 平均分、线长贡献与省墨贡献合计、非法条目计数。
 * 只读聚合；空排序返回零值视图，比率类字段在分母为零时落 0。
 */
data class PlumbdropweightBatchStats(
    val topCount: Int,
    val averageScore: Double,
    val totalLineShare: Double,
    val totalInkShare: Double,
    val invalidCount: Int,
    val schemeLabel: String
)

/**
 * 汇总宿主：从 Ranking 提取统计量，并支持两套方案的对照汇总。
 * 与 Host 解耦：排序口径变化不影响这里的计数字段。
 */
class PlumbdropweightStats {

    /** 汇总单张排序表：逐条累加得分与两段贡献占比。 */
    fun summarize(ranking: PlumbdropweightRanking): PlumbdropweightBatchStats {
        val top = ranking.top
        val avg = if (top.isEmpty()) 0.0 else top.sumOf { it.score } / top.size
        val lineShare = top.sumOf { it.lineShare }
        val inkShare = top.sumOf { it.inkShare }
        return PlumbdropweightBatchStats(
            topCount = top.size,
            averageScore = avg,
            totalLineShare = lineShare,
            totalInkShare = inkShare,
            invalidCount = ranking.invalidIds.size,
            schemeLabel = ranking.schemeLabel
        )
    }

    /** TopK 里靠线长胜出的条目数：线长占比过半记为线长主导。 */
    fun lineDominatedCount(stats: PlumbdropweightBatchStats, ranking: PlumbdropweightRanking): Int {
        return ranking.top.count { it.lineShare >= 0.5 }
    }

    /**
     * 两套方案平均分差：长线段优先平均分减均衡平均分。
     * 空表参与对照时按零分计，保证返回确定差值而不是 NaN。
     */
    fun schemeGap(
        balanced: PlumbdropweightRanking,
        linePriority: PlumbdropweightRanking
    ): Double {
        val left = summarize(linePriority).averageScore
        val right = summarize(balanced).averageScore
        return left - right
    }

    /** 贡献占比闭合度：逐条两段占比之和应接近 1；返回 TopK 平均闭合值。 */
    fun closureRatio(ranking: PlumbdropweightRanking): Double {
        if (ranking.top.isEmpty()) {
            return 0.0
        }
        val closed = ranking.top.count {
            kotlin.math.abs((it.lineShare + it.inkShare) - 1.0) <= 1e-9
        }
        return closed.toDouble() / ranking.top.size
    }

    /** TopK 平均线长贡献占比；空表返回 0。 */
    fun averageLineShare(ranking: PlumbdropweightRanking): Double {
        if (ranking.top.isEmpty()) return 0.0
        return ranking.top.sumOf { it.lineShare } / ranking.top.size
    }

    /** TopK 平均省墨贡献占比；空表返回 0。 */
    fun averageInkShare(ranking: PlumbdropweightRanking): Double {
        if (ranking.top.isEmpty()) return 0.0
        return ranking.top.sumOf { it.inkShare } / ranking.top.size
    }

    /** TopK 编号序列：供注记按名次落档，不展开得分细节。 */
    fun topIdList(ranking: PlumbdropweightRanking): List<String> {
        return ranking.top.map { it.id }
    }

    /** 批次参评率：有效条目占总条目比例；空批次返回 0。 */
    fun eligibleRatio(ranking: PlumbdropweightRanking): Double {
        if (ranking.total == 0) return 0.0
        val eligible = ranking.total - ranking.invalidIds.size
        return eligible.toDouble() / ranking.total
    }

    /** 得分落差：TopK 首名与末名得分差；不足两条返回 0。 */
    fun scoreSpread(ranking: PlumbdropweightRanking): Double {
        if (ranking.top.size < 2) return 0.0
        return ranking.top.first().score - ranking.top.last().score
    }
}
