package io.legado.app.core.host.rootgrainweight

/** 排序批次汇总：得分区间、两段贡献均值、方案标签、档位分布。 */
data class RootgrainweightStats(
    val total: Int,
    val schemeLabel: String,
    val avgScore: Double,
    val maxScore: Double,
    val minScore: Double,
    val avgAreaShare: Double,
    val avgHourShare: Double,
    val bandDistribution: Map<String, Int>,
    val areaLeaderId: String,
    val hourLeaderId: String,
    val tieGroupCount: Int,
    val areaSpread: Double,
    val hourSpread: Double,
    val areaDominated: Boolean,
    val bandCoverage: Int
)

/** 汇总器。空 ranks 返回零结构；均值分母只数已排序件。 */
class RootgrainweightStatsHost {

    fun summarize(report: RootgrainweightReport): RootgrainweightStats {
        val ranks = report.ranks
        if (ranks.isEmpty()) {
            return RootgrainweightStats(
                total = 0,
                schemeLabel = report.scheme.label,
                avgScore = 0.0,
                maxScore = 0.0,
                minScore = 0.0,
                avgAreaShare = 0.0,
                avgHourShare = 0.0,
                bandDistribution = emptyMap(),
                areaLeaderId = "",
                hourLeaderId = "",
                tieGroupCount = 0,
                areaSpread = 0.0,
                hourSpread = 0.0,
                areaDominated = false,
                bandCoverage = 0
            )
        }
        val avgScore = ranks.map { it.score }.sum() / ranks.size
        val avgArea = ranks.map { it.areaShare }.sum() / ranks.size
        val avgHour = ranks.map { it.hourShare }.sum() / ranks.size
        val bands = ranks.groupingBy { it.band }.eachCount()
        val areaLeader = RootgrainweightHost().areaLeader(ranks)
        val hourLeader = RootgrainweightHost().hourLeader(ranks)
        val ties = RootgrainweightHost().tieGroups(ranks).size
        val areaSpread = relativeSpread(ranks.map { it.areaMm2 })
        val hourSpread = relativeSpread(ranks.map { it.workHours })

        return RootgrainweightStats(
            total = ranks.size,
            schemeLabel = report.scheme.label,
            avgScore = avgScore,
            maxScore = ranks.maxOf { it.score },
            minScore = ranks.minOf { it.score },
            avgAreaShare = avgArea,
            avgHourShare = avgHour,
            bandDistribution = bands,
            areaLeaderId = areaLeader?.id ?: "",
            hourLeaderId = hourLeader?.id ?: "",
            tieGroupCount = ties,
            areaSpread = areaSpread,
            hourSpread = hourSpread,
            areaDominated = areaSpread >= hourSpread,
            bandCoverage = bands.size
        )
    }

    /** 极差相对离散度：与 Host 口径一致，空序列记 0。 */
    private fun relativeSpread(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val range = (values.maxOrNull() ?: 0.0) - (values.minOrNull() ?: 0.0)
        val mean = values.sum() / values.size
        if (mean <= 0.0) return range
        return range / mean
    }

    /** 逐件校验两段占比之和是否在容差内为 1，供回归对账。 */
    fun shareBalanceOk(ranks: List<RootgrainweightRank>, tolerance: Double = 1e-9): Boolean =
        ranks.all { kotlin.math.abs(it.areaShare + it.hourShare - 1.0) <= tolerance }

    /** 得分单调检查：名次表必须按分数降序。 */
    fun orderMonotonic(ranks: List<RootgrainweightRank>): Boolean =
        ranks.zipWithNext().all { it.first.score >= it.second.score }

    /** 某一档位的件数；档位标签未知返回 0。 */
    fun countByBand(ranks: List<RootgrainweightRank>, bandLabel: String): Int =
        ranks.count { it.band == bandLabel }
}
