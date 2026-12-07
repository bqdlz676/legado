package io.legado.app.core.host.sealweight

/**
 * 排序结果统计：刻画分数离散度与两维度的贡献占比，并支持两套方案对照。
 * 分层理由：Host 只负责排出顺序，“这份排序匀不匀、哪套维度在主导”归 Stats。
 */
data class WeightRankStats(
    val routeCount: Int,
    val bestScore: Double,
    val worstScore: Double,
    val scoreGap: Double,
    val avgDistanceShare: Double,
    val avgTimeShare: Double
)

data class SchemeComparison(
    val rankAgreement: Int,
    val topKOverlap: Int,
    val firstOrder: List<String>,
    val secondOrder: List<String>
)

/** 维度主导结论：leading 取 程距 / 时限 / 持平，两侧均值留档复核。 */
data class Dominance(
    val leading: String,
    val avgDistanceShare: Double,
    val avgTimeShare: Double
)

/** 三档线路计数：优先、可选、备选各几条。 */
data class BandCount(
    val preferred: Int,
    val standard: Int,
    val reserve: Int
)

object SealWeightStats {

    /**
     * 汇总单套方案的排序形态。
     * 贡献占比 = 该维度贡献 / 总分；总分为 0（全员同维）时占比记 0，避免除零。
     */
    fun summarize(ranking: List<RankedRoute>): WeightRankStats {
        if (ranking.isEmpty()) {
            return WeightRankStats(0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        val scores = ranking.map { it.score }
        val best = scores.minOrNull() ?: 0.0
        val worst = scores.maxOrNull() ?: 0.0
        var distanceShareSum = 0.0
        var timeShareSum = 0.0
        for (item in ranking) {
            val c = item.contribution
            if (c.totalScore > 0.0) {
                distanceShareSum += c.distancePart / c.totalScore
                timeShareSum += c.timePart / c.totalScore
            }
        }
        val n = ranking.size
        return WeightRankStats(
            routeCount = n,
            bestScore = best,
            worstScore = worst,
            scoreGap = worst - best,
            avgDistanceShare = distanceShareSum / n,
            avgTimeShare = timeShareSum / n
        )
    }

    /**
     * 两套方案对照：按名次逐位比较单号是否一致，并统计 TopK 交集。
     * 名次对齐按各自列表下标；两表长度不等时只比较较短的一段。
     */
    fun compare(first: List<RankedRoute>, second: List<RankedRoute>, k: Int): SchemeComparison {
        val limit = k.coerceAtMost(minOf(first.size, second.size))
        var agreement = 0
        val common = minOf(first.size, second.size)
        for (i in 0 until common) {
            if (first[i].routeId == second[i].routeId) agreement += 1
        }
        val firstTop = first.take(limit).map { it.routeId }.toSet()
        val secondTop = second.take(limit).map { it.routeId }.toSet()
        val overlap = (firstTop intersect secondTop).size
        return SchemeComparison(
            rankAgreement = agreement,
            topKOverlap = overlap,
            firstOrder = first.map { it.routeId },
            secondOrder = second.map { it.routeId }
        )
    }

    /**
     * 判定主导维度：平均贡献占比高的一侧为主导；差距在 0.05 以内记持平，
     * 防止浮点抖动把均势误判成单边主导。
     */
    fun dominance(stats: WeightRankStats): Dominance {
        val d = stats.avgDistanceShare
        val t = stats.avgTimeShare
        val leading = when {
            d - t > 0.05 -> "程距"
            t - d > 0.05 -> "时限"
            else -> "持平"
        }
        return Dominance(leading, d, t)
    }

    /** 两套方案下名次发生变化的线路数；名次对齐按单号在各自序列中的下标。 */
    fun flippedRoutes(first: List<RankedRoute>, second: List<RankedRoute>): Int {
        val firstIndex = first.mapIndexed { i, r -> r.routeId to i }.toMap()
        val secondIndex = second.mapIndexed { i, r -> r.routeId to i }.toMap()
        var flips = 0
        for ((id, pos) in firstIndex) {
            val other = secondIndex[id] ?: continue
            if (other != pos) flips += 1
        }
        return flips
    }

    /** 三档计数：复用 Host 的档位口径，避免两处阈值各写一份。 */
    fun bandCounts(ranking: List<RankedRoute>): BandCount {
        var preferred = 0
        var standard = 0
        var reserve = 0
        for (item in ranking) {
            when (SealWeightHost.bandOf(item.score)) {
                ScoreBand.PREFERRED -> preferred += 1
                ScoreBand.STANDARD -> standard += 1
                ScoreBand.RESERVE -> reserve += 1
            }
        }
        return BandCount(preferred, standard, reserve)
    }

    /** 分数四分位：返回 q1、中位、q3；空表回三个 0。 */
    fun scoreQuartiles(ranking: List<RankedRoute>): List<Double> {
        if (ranking.isEmpty()) return listOf(0.0, 0.0, 0.0)
        val sorted = ranking.map { it.score }.sorted()
        return listOf(percentile(sorted, 0.25), percentile(sorted, 0.5), percentile(sorted, 0.75))
    }

    /** 线性插值分位，口径与驿程统计层保持一致。 */
    private fun percentile(sorted: List<Double>, q: Double): Double {
        val pos = q * (sorted.size - 1)
        val lo = pos.toInt()
        val hi = minOf(lo + 1, sorted.size - 1)
        val frac = pos - lo
        return sorted[lo] * (1.0 - frac) + sorted[hi] * frac
    }
}
