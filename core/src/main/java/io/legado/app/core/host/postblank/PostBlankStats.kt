package io.legado.app.core.host.postblank

/**
 * 空态批量统计：汇总一批路线兜底结果的场景分布与数据完整度。
 * 分层理由：单件识别在 Host，批量健康度在 Stats；上层看板读本层即可。
 */
data class BlankBatchStats(
    val total: Int,
    val normalCount: Int,
    val degenerateCount: Int,
    val countsByScenario: Map<BlankScenario, Int>,
    val avgFiniteCoordRatio: Double,
    val avgFiniteMilesRatio: Double,
    val hasDegenerate: Boolean
)

/** 质量评级：A 完好，B 轻度缺损，C 需人工回查；score 为完整度百分制。 */
data class BlankQuality(
    val grade: String,
    val score: Double,
    val reviewCount: Int,
    val hints: List<String>
)

object PostBlankStats {

    /**
     * 汇总一批兜底结果。
     * 完整度比率按各路线自身站点数折算，站点为 0 时比率记 0，避免除零。
     */
    fun summarize(outcomes: List<BlankOutcome>): BlankBatchStats {
        val counts = mutableMapOf<BlankScenario, Int>()
        for (scenario in BlankScenario.values()) {
            counts[scenario] = 0
        }
        var coordRatioSum = 0.0
        var milesRatioSum = 0.0
        var normal = 0

        for (outcome in outcomes) {
            counts[outcome.scenario] = (counts[outcome.scenario] ?: 0) + 1
            if (outcome.scenario == BlankScenario.NORMAL) {
                normal += 1
            }
            if (outcome.stopCount > 0) {
                coordRatioSum += outcome.finiteCoordCount.toDouble() / outcome.stopCount
                milesRatioSum += outcome.finiteMilesCount.toDouble() / outcome.stopCount
            }
        }

        val n = outcomes.size
        return BlankBatchStats(
            total = n,
            normalCount = normal,
            degenerateCount = n - normal,
            countsByScenario = counts,
            avgFiniteCoordRatio = if (n > 0) coordRatioSum / n else 0.0,
            avgFiniteMilesRatio = if (n > 0) milesRatioSum / n else 0.0,
            hasDegenerate = normal < n
        )
    }

    /** 取某一场景的件数，缺场景记 0。 */
    fun countOf(stats: BlankBatchStats, scenario: BlankScenario): Int =
        stats.countsByScenario[scenario] ?: 0

    /** 场景是否需要人工回查：除 NORMAL 外全部视为待处置。 */
    fun needsReview(outcome: BlankOutcome): Boolean =
        outcome.scenario != BlankScenario.NORMAL

    /**
     * 质量评级：以坐标与里程完整度均值折百分制。
     * 九成以上 A，六成以上 B，其余 C；有退化路线时封顶不超过 B。
     */
    fun grade(stats: BlankBatchStats): BlankQuality {
        val completeness = (stats.avgFiniteCoordRatio + stats.avgFiniteMilesRatio) / 2.0
        val score = completeness * 100.0
        var letter = when {
            score >= 90.0 -> "A"
            score >= 60.0 -> "B"
            else -> "C"
        }
        if (stats.hasDegenerate && letter == "A") letter = "B"
        val hints = remediationHints(stats)
        return BlankQuality(
            grade = letter,
            score = score,
            reviewCount = stats.degenerateCount,
            hints = hints
        )
    }

    /** 待回查场景的处置建议清单，按严重度去重保留。 */
    fun remediationHints(stats: BlankBatchStats): List<String> {
        val hints = mutableListOf<String>()
        for ((scenario, count) in stats.countsByScenario) {
            if (count == 0 || scenario == BlankScenario.NORMAL) continue
            val severity = PostBlankHost.severityOf(scenario)
            hints.add("${severity.advice}（${scenario.name} ×$count）")
        }
        return hints
    }

    /** 各场景严重度级别表，供看板按级别排序，不重复计算枚举顺序。 */
    fun severityBoard(stats: BlankBatchStats): List<Pair<BlankScenario, Int>> =
        BlankScenario.values().map { it to PostBlankHost.severityOf(it).level }

    /** 单条结果的处置建议直取严重度文案，避免界面再写一套场景到建议的映射。 */
    fun adviceOf(outcome: BlankOutcome): String =
        PostBlankHost.severityOf(outcome.scenario).advice

    /** 完整度是否达标：坐标与里程完整度都不低于给定阈值才算过关。 */
    fun meetsThreshold(stats: BlankBatchStats, threshold: Double): Boolean =
        stats.avgFiniteCoordRatio >= threshold && stats.avgFiniteMilesRatio >= threshold

    /** 体检结果中健康站数，供单条路线直接读完好率。 */
    fun validStopCount(inspection: StopInspection): Int =
        inspection.statuses.count { it == StopStatus.VALID }

    /** 单条结果的里程完整度；无站记 0。 */
    fun milesRatio(outcome: BlankOutcome): Double =
        if (outcome.stopCount == 0) 0.0 else outcome.finiteMilesCount.toDouble() / outcome.stopCount

    /** 单条结果的坐标完整度；无站记 0。 */
    fun coordRatio(outcome: BlankOutcome): Double =
        if (outcome.stopCount == 0) 0.0 else outcome.finiteCoordCount.toDouble() / outcome.stopCount
}
