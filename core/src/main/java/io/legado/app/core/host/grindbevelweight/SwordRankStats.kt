package io.legado.app.core.host.grindbevelweight

/**
 * 排序报告汇总统计。
 * 用途：看 Top 梯队的得分离散度、硬度/工时贡献的整体偏向，判断方案是否偏科。
 */
data class RankStats(
    val rowCount: Int,
    val topId: String?,
    val averageScore: Double,
    val scoreSpread: Double,
    val averageHardnessShare: Double,
    val averageLaborShare: Double,
    val invalidCount: Int
)

/** 汇总器：从排序报告上提取梯队统计量。 */
class SwordRankStats {

    /** 空报告兜底：计数为零、榜首为空、各均值为零，不抛异常。 */
    fun summarize(report: RankReport): RankStats {
        val rows = report.rows
        if (rows.isEmpty()) {
            return RankStats(
                rowCount = 0,
                topId = null,
                averageScore = 0.0,
                scoreSpread = 0.0,
                averageHardnessShare = 0.0,
                averageLaborShare = 0.0,
                invalidCount = report.invalidCount
            )
        }

        val avgScore = rows.sumOf { it.score } / rows.size
        val spread = rows.maxOf { it.score } - rows.minOf { it.score }
        val avgHard = rows.sumOf { it.hardnessShare } / rows.size
        val avgLabor = rows.sumOf { it.laborShare } / rows.size

        return RankStats(
            rowCount = rows.size,
            topId = rows.firstOrNull()?.entry?.id,
            averageScore = avgScore,
            scoreSpread = spread,
            averageHardnessShare = avgHard,
            averageLaborShare = avgLabor,
            invalidCount = report.invalidCount
        )
    }

    /** 榜首条目：取名次第一者；报告为空返回 null，由调用方判空。 */
    fun topEntry(report: RankReport): RankedRow? =
        report.rows.firstOrNull { it.rank == 1 }

    /** 偏科判定：硬度平均占比超过 0.7 视为硬度优先型梯队，反之为工时偏多型。 */
    fun biasLabel(stats: RankStats): String = when {
        stats.rowCount == 0 -> "空梯队"
        stats.averageHardnessShare > 0.7 -> "硬度偏科"
        stats.averageLaborShare > 0.7 -> "工时偏科"
        else -> "均衡"
    }

    /** 得分档：按得分把行分成高/中/低三档，阈值引用 ScoreTiers 单源常量。 */
    fun scoreTier(row: RankedRow): String = when {
        row.score >= ScoreTiers.HIGH -> "高档"
        row.score >= ScoreTiers.MID -> "中档"
        else -> "低档"
    }

    /** 各档行数：返回高、中、低三档计数，顺序固定。 */
    fun tierCounts(rows: List<RankedRow>): Map<String, Int> {
        val counts = mutableMapOf("高档" to 0, "中档" to 0, "低档" to 0)
        rows.forEach { counts[scoreTier(it)] = (counts[scoreTier(it)] ?: 0) + 1 }
        return counts.toMap()
    }

    /** 最高分：榜单内取最大得分；空榜回零。 */
    fun maxScore(rows: List<RankedRow>): Double =
        rows.maxOfOrNull { it.score } ?: 0.0

    /** 最低分：榜单内取最小得分；空榜回零。 */
    fun minScore(rows: List<RankedRow>): Double =
        rows.minOfOrNull { it.score } ?: 0.0

    /** 得分中位数：偶数件取中间两均值，观察梯队是否拉开差距。 */
    fun medianScore(rows: List<RankedRow>): Double {
        if (rows.isEmpty()) return 0.0
        val sorted = rows.map { it.score }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 名次翻转数：名次差绝对值大于等于 2 的条目数，反映方案切换的影响面。 */
    fun flippedCount(deltas: List<RankDelta>): Int =
        deltas.count { kotlin.math.abs(it.delta) >= 2 }

    /** 硬度榜首：取硬度贡献占比最高者；空榜返回 null。 */
    fun hardnessLeader(rows: List<RankedRow>): RankedRow? =
        rows.maxByOrNull { it.hardnessShare }

    /** 工时榜首：取工时贡献占比最高者；空榜返回 null。 */
    fun laborLeader(rows: List<RankedRow>): RankedRow? =
        rows.maxByOrNull { it.laborShare }

    /** 梯队齐整度：得分极差小于 0.15 视为齐整，否则视为拉开。 */
    fun spreadLabel(rows: List<RankedRow>): String {
        if (rows.size < 2) return "单件"
        val spread = maxScore(rows) - minScore(rows)
        return if (spread < 0.15) "齐整" else "拉开"
    }

    /** 高档行数：得分达到高档阈值的条目数，供榜单首页取尖子件。 */
    fun highTierCount(rows: List<RankedRow>): Int =
        rows.count { it.score >= ScoreTiers.HIGH }

    /** 榜单是否有并列：得分相邻名次相等即视为有并列，展示时需提示同档。 */
    fun hasTie(rows: List<RankedRow>): Boolean {
        if (rows.size < 2) return false
        val scores = rows.map { it.score }
        return scores.distinct().size < scores.size
    }
}
