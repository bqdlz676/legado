package io.legado.app.core.host.drillheadweight

/**
 * 双权重排序汇总 Stats。
 * 为什么单独成件：排序在 Host，批次均分、最优件与两段贡献合计在此聚合，
 * Host 保持无状态；汇总只吃 Ranking，空排序返回零值确定对象。
 * 适用条件：无件时最优件记空串、各项记零，不抛异常、不给 null。
 */

/** 排序汇总结果：件数、均分、最优件及其得分、成器段与工时段贡献合计。 */
data class DrillheadweightSummary(
    val total: Int,
    val avgScore: Double,
    val bestPieceId: String,
    val bestScore: Double,
    val yieldShareTotal: Double,
    val hourShareTotal: Double
)

/** 汇总执行器：按全量有序列表统计，TopK 不参与均值，避免截尾拉偏。 */
class DrillheadweightStats {

    /**
     * 汇总一次排序结果。
     * 空态兜底：无件时全部记零；均分分母先判件数，杜绝除零。
     */
    fun summarize(ranking: DrillheadweightRanking): DrillheadweightSummary {
        val all = ranking.all
        if (all.isEmpty()) {
            return DrillheadweightSummary(
                total = 0,
                avgScore = 0.0,
                bestPieceId = "",
                bestScore = 0.0,
                yieldShareTotal = 0.0,
                hourShareTotal = 0.0
            )
        }

        val avgScore = all.sumOf { it.score } / all.size
        // 列表非空已保证，首元素即排名第一；rank 由 Host 按序写入
        val best = all.first()
        val yieldShareTotal = all.sumOf { it.yieldShare }
        val hourShareTotal = all.sumOf { it.hourShare }

        return DrillheadweightSummary(
            total = all.size,
            avgScore = avgScore,
            bestPieceId = best.pieceId,
            bestScore = best.score,
            yieldShareTotal = yieldShareTotal,
            hourShareTotal = hourShareTotal
        )
    }

    /** 两套方案在同一批件上的均分差，供上层判断方案倾向；空批记零。 */
    fun scoreGap(first: DrillheadweightRanking, second: DrillheadweightRanking): Double {
        if (first.all.isEmpty() || second.all.isEmpty()) return 0.0
        val a = first.all.sumOf { it.score } / first.all.size
        val b = second.all.sumOf { it.score } / second.all.size
        return a - b
    }

    /** 得分中位数：比均分更抗极端件拉偏；空排序记零。 */
    fun medianScore(ranking: DrillheadweightRanking): Double {
        val scores = ranking.all.map { it.score }
        if (scores.isEmpty()) return 0.0
        val sorted = scores.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid]
        else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 末位件号：全量最后一名；空排序返回空串，不补零分件号冒充末位。 */
    fun worstPieceId(ranking: DrillheadweightRanking): String =
        ranking.all.lastOrNull()?.pieceId ?: ""

    /**
     * 头部集中度：前 K 件得分占全批得分之比。
     * 为什么需要：判断成绩是否集中在少数几件；总分非正记零，杜绝除零。
     */
    fun topConcentration(ranking: DrillheadweightRanking, k: Int): Double {
        val all = ranking.all
        if (all.isEmpty() || k <= 0) return 0.0
        val total = all.sumOf { it.score }
        if (total <= 0.0) return 0.0
        val head = all.take(k.coerceAtMost(all.size)).sumOf { it.score }
        return head / total
    }

    /** 全批成器段平均占比：反映排序中成器指标的平均贡献权重。 */
    fun avgYieldShare(ranking: DrillheadweightRanking): Double {
        if (ranking.all.isEmpty()) return 0.0
        return ranking.all.sumOf { it.yieldShare } / ranking.all.size
    }

    /** 全批工时段平均占比：反映排序中工时指标的平均贡献权重。 */
    fun avgHourShare(ranking: DrillheadweightRanking): Double {
        if (ranking.all.isEmpty()) return 0.0
        return ranking.all.sumOf { it.hourShare } / ranking.all.size
    }

    /** 两套可选方案的文案列表：供上层方案切换 UI 枚举。 */
    fun availableSchemes(): List<String> =
        WeightScheme.entries.map { DrillheadweightSchemes.description(it) }

    /** 得分极差：最高减最低，衡量批次成绩离散度；空排序记零，避免空批除零出 NaN。 */
    fun scoreSpread(ranking: DrillheadweightRanking): Double {
        if (ranking.all.isEmpty()) return 0.0
        return ranking.all.maxOf { it.score } - ranking.all.minOf { it.score }
    }

    /** 成器率归一化最高的件号：单看成器指标的榜首；空排序返回空串。 */
    fun bestYieldPiece(ranking: DrillheadweightRanking): String =
        ranking.all.maxByOrNull { it.normYield }?.pieceId ?: ""

    /** 工时归一化最高（工时最低）的件号：单看工效的榜首；空排序返回空串。 */
    fun bestHourPiece(ranking: DrillheadweightRanking): String =
        ranking.all.maxByOrNull { it.normHourTerm }?.pieceId ?: ""

    /** 得分高于均分的件数：供判断中上水平占比；空排序记零。 */
    fun aboveAverageCount(ranking: DrillheadweightRanking): Int {
        if (ranking.all.isEmpty()) return 0
        val avg = ranking.all.sumOf { it.score } / ranking.all.size
        return ranking.all.count { it.score > avg }
    }

    /** 全批得分序列：按排名顺序返回，供绘制成绩分布；空排序返回空表。 */
    fun scoreList(ranking: DrillheadweightRanking): List<Double> =
        ranking.all.map { it.score }

    /** 前 K 件号列表：按排名顺序；K 非正或超件数按实际可截取长度处理。 */
    fun topPieceIds(ranking: DrillheadweightRanking, k: Int): List<String> {
        if (k <= 0) return emptyList()
        return ranking.all.take(k.coerceAtMost(ranking.all.size)).map { it.pieceId }
    }

    /** 末位得分：全量最低分；空排序记零。 */
    fun worstScore(ranking: DrillheadweightRanking): Double =
        ranking.all.minOfOrNull { it.score } ?: 0.0

    /** 全批得分总和：头部集中度等指标的分母参考；空排序记零。 */
    fun totalScore(ranking: DrillheadweightRanking): Double =
        ranking.all.sumOf { it.score }

    /** 名次件号对照表：返回件号到名次的列表，按排名顺序排列。 */
    fun rankPairs(ranking: DrillheadweightRanking): List<Pair<String, Int>> =
        ranking.all.map { it.pieceId to it.rank }

    /** 按件号查名次：未找到返回 0，供上层定位单件排名。 */
    fun rankOf(ranking: DrillheadweightRanking, pieceId: String): Int =
        ranking.all.firstOrNull { it.pieceId == pieceId }?.rank ?: 0

    /** 本次排序使用的方案名：透传 Ranking 中的方案标签。 */
    fun schemeName(ranking: DrillheadweightRanking): String = ranking.scheme

    /**
     * 两段贡献合计：返回成器段与工时段的加权总分。
     * 为什么单独取：复核两段是否覆盖全部分数；空排序返回 (0,0)。
     */
    fun segmentTotals(ranking: DrillheadweightRanking): Pair<Double, Double> {
        if (ranking.all.isEmpty()) return 0.0 to 0.0
        val yieldTotal = ranking.all.sumOf { it.yieldShare }
        val hourTotal = ranking.all.sumOf { it.hourShare }
        return yieldTotal to hourTotal
    }

    /** 是否榜首件：件号与第一名一致才记 true；空排序记 false。 */
    fun isTopPiece(ranking: DrillheadweightRanking, pieceId: String): Boolean {
        val first = ranking.all.firstOrNull() ?: return false
        return first.pieceId == pieceId
    }
}
