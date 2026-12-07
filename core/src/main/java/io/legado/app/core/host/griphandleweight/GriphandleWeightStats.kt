package io.legado.app.core.host.griphandleweight

/**
 * 排序批次汇总：榜内分数区间、主导口径计数、平均贡献占比、品级分布与分数中位值，
 * 以及两套方案榜内重合度。空批次返回全零确定对象；所有均值先判空集，避免除零。
 */
object GriphandleWeightStats {

    /** 汇总结果：scoreSpread 为榜内最高分减最低分；loadDominantCount 为承重段占比过半的条目数；
     *  bandCounts 下标与 GriphandleBand 枚举顺序（S/A/B/C）对齐。 */
    data class GriphandleWeightStatsReport(
        val total: Int,
        val listedCount: Int,
        val topScore: Double,
        val bottomScore: Double,
        val scoreSpread: Double,
        val medianScore: Double,
        val loadDominantCount: Int,
        val hourDominantCount: Int,
        val avgLoadShare: Double,
        val avgHourShare: Double,
        val bandCounts: List<Int>,
        val weakCount: Int,
        val weakRate: Double,
        val avgScore: Double,
        val rejectedCount: Int,
        val scoreTopShare: Double,
        val topThreeIds: List<String>
    )

    fun summarize(result: GriphandleWeightResult): GriphandleWeightStatsReport {
        val entries = result.topK
        val listed = entries.size
        val top = if (listed == 0) 0.0 else entries.maxOf { it.score }
        val bottom = if (listed == 0) 0.0 else entries.minOf { it.score }
        val spread = top - bottom
        val median = if (listed == 0) 0.0 else medianOf(entries.map { it.score })
        // 主导口径按占比是否过半判定；两段占比之和恒为 1，故一条至多归一类。
        val loadDominant = entries.count { it.loadShare >= 0.5 }
        val hourDominant = listed - loadDominant
        val avgLoad = if (listed == 0) 0.0 else entries.map { it.loadShare }.average()
        val avgHour = if (listed == 0) 0.0 else entries.map { it.hourShare }.average()
        val bandCounts = GriphandleBand.values().map { band ->
            entries.count { it.bandLabel == band.label }
        }
        val weakCount = entries.count { it.weakFlag }
        val weakRate = if (listed == 0) 0.0 else weakCount.toDouble() / listed
        val avgScore = if (listed == 0) 0.0 else entries.map { it.score }.average()
        val rejectedCount = entries.count { it.bandLabel == GriphandleBand.C.label }
        val scoreSum = entries.map { it.score }.sum()
        val scoreTopShare = if (scoreSum > 0.0) top / scoreSum else 0.0
        val topThree = entries.take(3).map { it.id }
        return GriphandleWeightStatsReport(
            total = result.total,
            listedCount = listed,
            topScore = top,
            bottomScore = bottom,
            scoreSpread = spread,
            medianScore = median,
            loadDominantCount = loadDominant,
            hourDominantCount = hourDominant,
            avgLoadShare = avgLoad,
            avgHourShare = avgHour,
            bandCounts = bandCounts,
            weakCount = weakCount,
            weakRate = weakRate,
            avgScore = avgScore,
            rejectedCount = rejectedCount,
            scoreTopShare = scoreTopShare,
            topThreeIds = topThree
        )
    }

    /** 两套方案榜内 id 重合数：用于判断排序结论对权重选择是否敏感；
     *  重合度低说明两口径拉扯明显，定稿前需复核条目数据。 */
    fun schemeAgreement(first: List<String>, second: List<String>): Int {
        if (first.isEmpty() || second.isEmpty()) return 0
        return first.toSet().intersect(second.toSet()).size
    }

    /** 中位值：偶数件取中间两项均值；先排序再取中，避免依赖原始顺序。 */
    private fun medianOf(values: List<Double>): Double {
        val sorted = values.sorted()
        val n = sorted.size
        return if (n % 2 == 1) {
            sorted[n / 2]
        } else {
            (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
        }
    }
}
