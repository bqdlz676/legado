package io.legado.app.core.recommend.score

import io.legado.app.core.recommend.source.CandidateAggregator
import io.legado.app.core.recommend.source.CandidateAggregator.UnifiedCandidate
import kotlin.math.max

/**
 * 可配置权重打分器：基于新鲜度、完成度、相似度等可解释因子对归一候选算分，权重外部可注入，
 * 每项因子都返回分项得分，便于调试与向用户展示「为什么推这本」。
 *
 * 为什么需要它：既有 [io.legado.app.core.recommend.NextReadSuggester] 的加分档是件内常量、与续读
 * 规则强耦合；推荐主链路需要一份因子口径独立、权重可随场景调整、分项可回源的通用打分层。本件只吃
 * [UnifiedCandidate] 归一模型，纯函数：不读存储、不读系统时钟（时刻由 `nowMs` 入参带入）、
 * 不起线程、不 import 平台与 ui 包。
 *
 * 〔口径〕
 * - 各因子先归一到 0..1，再乘对应权重；权重为 0 的因子直接归零，不影响总分。
 * - 确定性：同入参两次调用总分与分项逐字段一致；同分并列按 id 字典序升序保稳定序。
 * - 非法因子输入（进度越界、时刻晚于 now、非有限权重）一律夹紧 / 归零，不抛异常、不产 NaN。
 */
object RecommendationScorer {

    /** 默认新鲜度权重：近期活跃度是辅助信号，不压过口味相似度。 */
    const val DEFAULT_W_FRESHNESS: Double = 1.0

    /** 默认完成度权重：在读续读价值是推荐主信号之一，与口味同档。 */
    const val DEFAULT_W_COMPLETION: Double = 1.0

    /** 默认相似度权重：作者 / 标签命中是长期口味最强信号。 */
    const val DEFAULT_W_SIMILARITY: Double = 1.0

    /** 默认来源权重：多路召回的来源背书为弱信号，低于口味与续读。 */
    const val DEFAULT_W_SOURCE: Double = 0.5

    /** 新鲜度线性衰减窗（毫秒）：距上次打开满此天数新鲜分落 0；兜底 30 天为月度阅读周期。 */
    private const val FRESHNESS_WINDOW_MS: Long = 30L * 86_400_000L

    /** 从未打开候选的新鲜度基线：兜底给一档可被其他因子抬升的起点，不罚零分。 */
    internal const val NEVER_OPENED_FRESHNESS: Double = 0.15

    /** 相似度中作者命中占比；其余归标签命中。兜底口径：作者口味强于单标签。 */
    private const val AUTHOR_SIMILARITY_SHARE: Double = 0.6

    /** 相似度中标签命中占比。 */
    private const val TAG_SIMILARITY_SHARE: Double = 0.4

    /**
     * 可配置权重（不可变）；任一权重越界（负 / NaN / 无穷）夹紧为 0.0。
     *
     * @param freshness 新鲜度因子权重。
     * @param completion 完成度（续读价值）因子权重。
     * @param similarity 口味相似度因子权重。
     * @param source 来源背书因子权重。
     */
    data class ScoreWeights(
        val freshness: Double = DEFAULT_W_FRESHNESS,
        val completion: Double = DEFAULT_W_COMPLETION,
        val similarity: Double = DEFAULT_W_SIMILARITY,
        val source: Double = DEFAULT_W_SOURCE,
    ) {
        internal fun safe(): ScoreWeights = copy(
            freshness = nonNeg(freshness),
            completion = nonNeg(completion),
            similarity = nonNeg(similarity),
            source = nonNeg(source),
        )

        private fun nonNeg(value: Double): Double = if (value.isFinite() && value > 0.0) value else 0.0
    }

    /** 口味提示（不可变）：归一在打分期完成；两项全空时相似度因子归零，走冷启动基线。 */
    data class TasteHint(
        val preferredAuthors: Set<String>,
        val preferredTags: Set<String>,
    )

    /** 分项得分留痕：四因子各自的 0..1 归一值；非命中项为 0.0。 */
    data class FactorScore(
        val freshness: Double,
        val completion: Double,
        val similarity: Double,
        val source: Double,
    )

    /** 打分出口条目：候选本体 + 总分 + 分项明细。 */
    data class ScoredCandidate(
        val candidate: UnifiedCandidate,
        val total: Double,
        val factors: FactorScore,
    )

    /**
     * 对一批归一候选打分并按总分降序出榜。
     *
     * @param candidates 聚合后的归一候选。
     * @param hint 口味提示；全空时相似度归零。
     * @param nowMs 当前时刻（毫秒 epoch）；新鲜度只从本入参推算，函数内部不读系统时钟。
     * @param weights 因子权重；不传走默认权重。
     */
    fun score(
        candidates: List<UnifiedCandidate>,
        hint: TasteHint,
        nowMs: Long,
        weights: ScoreWeights = ScoreWeights(),
    ): List<ScoredCandidate> {
        val w = weights.safe()
        val authors = hint.preferredAuthors.map { normalize(it) }.filter { it.isNotEmpty() }.toSet()
        val tags = hint.preferredTags.map { normalize(it) }.filter { it.isNotEmpty() }.toSet()
        return candidates.map { scoreOne(it, authors, tags, nowMs, w) }
            .sortedWith(compareByDescending<ScoredCandidate> { it.total }.thenBy { it.candidate.id })
    }

    /** 逐条算四因子并求和；分项独立计算，便于回源总分构成。 */
    private fun scoreOne(
        candidate: UnifiedCandidate,
        authors: Set<String>,
        tags: Set<String>,
        nowMs: Long,
        w: ScoreWeights,
    ): ScoredCandidate {
        // 权重为 0 的因子直接归零：分项快照不落原始归一值，避免零权重因子被误读为命中信号。
        val freshness = if (w.freshness > 0.0) freshnessFactor(candidate, nowMs) else 0.0
        val completion = if (w.completion > 0.0) completionFactor(candidate) else 0.0
        val similarity = if (w.similarity > 0.0) similarityFactor(candidate, authors, tags) else 0.0
        val source = if (w.source > 0.0) sourceFactor(candidate) else 0.0

        val factors = FactorScore(freshness, completion, similarity, source)
        val total = w.freshness * freshness +
            w.completion * completion +
            w.similarity * similarity +
            w.source * source

        return ScoredCandidate(candidate, total, factors)
    }

    /** 新鲜度：近期打开线性衰减；从未打开给基线分；时刻晚于 now 按偏斜归零处理。 */
    private fun freshnessFactor(candidate: UnifiedCandidate, nowMs: Long): Double {
        if (candidate.lastOpenedAt <= 0L) return NEVER_OPENED_FRESHNESS
        val ageMs = (nowMs - candidate.lastOpenedAt).coerceAtLeast(0L)
        return max(0.0, 1.0 - ageMs.toDouble() / FRESHNESS_WINDOW_MS.toDouble())
    }

    /** 完成度：未弃、未读完的在读书按进度取续读价值；已读完 / 已弃为 0。 */
    private fun completionFactor(candidate: UnifiedCandidate): Double {
        if (candidate.finished || candidate.abandoned) return 0.0
        return candidate.progress.coerceIn(0.0, 1.0)
    }

    /** 相似度：作者命中占大头，任一标签命中补小头；归一到 0..1。 */
    private fun similarityFactor(
        candidate: UnifiedCandidate,
        authors: Set<String>,
        tags: Set<String>,
    ): Double {
        val authorHit = if (authors.contains(normalize(candidate.author))) 1.0 else 0.0
        val tagHit = if (candidate.tags.any { normalize(it) in tags }) 1.0 else 0.0
        return (AUTHOR_SIMILARITY_SHARE * authorHit + TAG_SIMILARITY_SHARE * tagHit).coerceIn(0.0, 1.0)
    }

    /** 来源背书：合并权重相对封顶值的占比，0..1；上限取自聚合器常量，避免两处各写一份魔法数。 */
    private fun sourceFactor(candidate: UnifiedCandidate): Double =
        (candidate.mergedWeight / CandidateAggregator.SOURCE_WEIGHT_CAP).coerceIn(0.0, 1.0)

    /** 归一化键：去首尾空白 + 转小写；中文不受小写影响，不做进一步折叠。 */
    private fun normalize(raw: String): String = raw.trim().lowercase()
}
