package io.legado.app.core.sourcescore.metric

/**
 * 指标归一化器：把原始计数汇总折算到 0..1，缺样本置中性值（纯 JVM 纯函数）。
 *
 * 〔职责边界〕本件只做三项归一；权重合成归 weigh 子包，筛选排名归 rank 子包。
 * 三包同概念件按 FQN 隔离，本件不引用 weigh / rank 符号。
 *
 * 〔纯函数承诺〕不修改入参 [stats]；不读时钟 / 日志 / 随机；不产 NaN：非有限比率夹紧到区间内。
 */
object MetricScorer {

    // —— 时延分档阈值（毫秒）：档内取固定分值，避免线性拟合放大偶发抖动 ——

    /** 快档上界：平均耗时 ≤ 此值得满分。 */
    private const val FAST_MAX_MS: Long = 200L

    /** 良档上界：平均耗时 ≤ 此值得 0.8。 */
    private const val OK_MAX_MS: Long = 600L

    /** 中档上界：平均耗时 ≤ 此值得中性档 0.5。 */
    private const val SLOW_MAX_MS: Long = 1200L

    /** 差档上界：平均耗时 ≤ 此值得 0.3；超出得 0.1。 */
    private const val POOR_MAX_MS: Long = 3000L

    /** 快档分值。 */
    private const val SCORE_FAST: Double = 1.0

    /** 良档分值。 */
    private const val SCORE_OK: Double = 0.8

    /** 中档分值（与中性值同档，慢但不可耻）。 */
    private const val SCORE_MID: Double = 0.5

    /** 慢档分值。 */
    private const val SCORE_SLOW: Double = 0.3

    /** 极差档分值。 */
    private const val SCORE_POOR: Double = 0.1

    /**
     * 计算三项归一得分。
     *
     * @param stats 原始计数汇总；本函数只读不写
     * @return 归一结果；任一指标缺样本时该项取 [MetricScore.NEUTRAL]，[MetricScore.neutral] 置真
     */
    fun score(stats: MetricStats): MetricScore {
        val tryCount = stats.successCount + stats.failCount
        val successRate = if (tryCount > 0) {
            clamp(stats.successCount.toDouble() / tryCount)
        } else {
            MetricScore.NEUTRAL
        }

        val latencyScore = if (stats.latencyCount > 0) {
            band(stats.latencySumMs.toDouble() / stats.latencyCount)
        } else {
            MetricScore.NEUTRAL
        }

        val completeness = if (stats.chaptersTotal > 0) {
            clamp(stats.chaptersOk.toDouble() / stats.chaptersTotal)
        } else {
            MetricScore.NEUTRAL
        }

        // 任一指标缺样本即标中性：上层可据此区分「证据不足」与「表现平平」。
        val neutral = tryCount <= 0 || stats.latencyCount <= 0 || stats.chaptersTotal <= 0
        return MetricScore(successRate, latencyScore, completeness, neutral)
    }

    /** 平均耗时分档：边界值归入较优档（≤ 阈值即落该档）。 */
    private fun band(avgMs: Double): Double = when {
        !avgMs.isFinite() -> MetricScore.MIN
        avgMs <= FAST_MAX_MS -> SCORE_FAST
        avgMs <= OK_MAX_MS -> SCORE_OK
        avgMs <= SLOW_MAX_MS -> SCORE_MID
        avgMs <= POOR_MAX_MS -> SCORE_SLOW
        else -> SCORE_POOR
    }

    /** 夹紧到 [0,1]；非有限值按下界处理，防止脏比率产 NaN 污染后续加权。 */
    private fun clamp(value: Double): Double = when {
        !value.isFinite() -> MetricScore.MIN
        value < MetricScore.MIN -> MetricScore.MIN
        value > MetricScore.MAX -> MetricScore.MAX
        else -> value
    }
}
