package io.legado.app.core.a2.recommend2

/**
 * 推荐打分域三态判定。
 *
 * 为什么独立成 sealed：每条打分都要区分「加权原值」「越界夹取到 [0,1]」「非法兜底」，
 * 排序层与统计层按分支处理，不靠布尔标志拼三态；封成 sealed 后穷举编译期可查。
 */
sealed interface Recommend2Verdict {

    /** 加权得分落在 [0,1] 之内，原值采用。 */
    object Assumed : Recommend2Verdict

    /** 得分越界被夹到 [0,1] 边界。 */
    object Clamped : Recommend2Verdict

    /** 输入非法（NaN、权重和 ≤0 等），得分回退 0，口径不可信。 */
    object Invalid : Recommend2Verdict
}

/**
 * 单条打分结果。
 *
 * @param id 候选标识
 * @param score 加权得分（夹到 [0,1]）
 * @param bucket 分桶标签：excellent / good / fair / poor / invalid
 * @param coldStart 是否冷启动回退（无有效信号，取基线分）
 * @param verdict 三态判定
 */
data class ScoredItem(
    val id: String,
    val score: Double,
    val bucket: String,
    val coldStart: Boolean,
    val verdict: Recommend2Verdict,
)

/**
 * 打分引擎：多信号加权平均、阈值分桶、冷启动回退。
 *
 * 为什么分母保留全部权重：候选缺信号不补 1 也不剔除权重，分子只在「信号与权重都在」的
 * 交集上累加，分母仍为全部正权重；缺失信号按 0 计入分子，避免把缺信号候选抬到满分。
 */
object ScoreEngine {

    /** 桶标签常量：与分桶阈值顺序一一对应。 */
    const val BUCKET_EXCELLENT = "excellent"
    const val BUCKET_GOOD = "good"
    const val BUCKET_FAIR = "fair"
    const val BUCKET_POOR = "poor"
    const val BUCKET_INVALID = "invalid"

    /** 得分合法区间下界。 */
    private const val SCORE_MIN = 0.0

    /** 得分合法区间上界。 */
    private const val SCORE_MAX = 1.0

    /**
     * 对单个候选打分。
     *
     * @param id 候选标识
     * @param signals 信号取值表
     * @param weights 信号权重表
     * @param coldStartScore 冷启动基线分
     * @param thresholds 分桶阈值（降序）：依次对应 excellent / good / fair
     */
    fun score(
        id: String,
        signals: Map<String, Double>,
        weights: Map<String, Double>,
        coldStartScore: Double,
        thresholds: List<Double>,
    ): ScoredItem {
        val hasNaN = signals.values.any { it.isNaN() } || weights.values.any { it.isNaN() }
        val weightSum = weights.values.filter { it > 0.0 }.sum()
        val invalid = hasNaN || weightSum <= 0.0 || thresholds.isEmpty()

        if (invalid) {
            return ScoredItem(
                id = id,
                score = 0.0,
                bucket = BUCKET_INVALID,
                coldStart = false,
                verdict = Recommend2Verdict.Invalid,
            )
        }

        val intersection = signals.keys.filter { it in weights }
        val coldStart = intersection.isEmpty()

        if (coldStart) {
            val fallback = coldStartScore.coerceIn(SCORE_MIN, SCORE_MAX)
            return ScoredItem(
                id = id,
                score = fallback,
                bucket = bucketOf(fallback, thresholds),
                coldStart = true,
                verdict = Recommend2Verdict.Assumed,
            )
        }

        var weightedSum = 0.0
        for (key in intersection) {
            val signal = signals.getValue(key)
            val weight = weights.getValue(key)
            weightedSum += signal * weight
        }
        val totalWeight = weights.values.filter { it > 0.0 }.sum()
        val raw = if (totalWeight <= 0.0) 0.0 else weightedSum / totalWeight

        var clamped = false
        var score = raw
        if (score < SCORE_MIN) {
            score = SCORE_MIN
            clamped = true
        }
        if (score > SCORE_MAX) {
            score = SCORE_MAX
            clamped = true
        }
        val verdict = if (clamped) Recommend2Verdict.Clamped else Recommend2Verdict.Assumed

        return ScoredItem(
            id = id,
            score = score,
            bucket = bucketOf(score, thresholds),
            coldStart = false,
            verdict = verdict,
        )
    }

    /** 按降序阈值归桶；阈值之外落 poor。 */
    private fun bucketOf(score: Double, thresholds: List<Double>): String {
        val ordered = thresholds.sortedDescending()
        val labels = listOf(BUCKET_EXCELLENT, BUCKET_GOOD, BUCKET_FAIR)
        ordered.forEachIndexed { index, boundary ->
            if (score >= boundary) {
                return labels.getOrElse(index) { BUCKET_POOR }
            }
        }
        return BUCKET_POOR
    }
}
