package io.legado.app.core.text.layout.geo

/**
 * 消歧结论三态。
 *
 * - [Unique]：排序与并列裁决后只余一个首选。
 * - [Ambiguous]：榜首在分值、级别、上下文三键上仍与次榜首并列；带前三个候选交上层取舍，不硬选。
 * - [None]：无候选，或全部候选分值为 0（无有效对照）；首选留空。
 */
sealed interface ResolutionVerdict {
    data object Unique : ResolutionVerdict
    data object Ambiguous : ResolutionVerdict
    data object None : ResolutionVerdict
}

/**
 * 排序后的单条候选：得分、逐项理由，以及裁决用的两个并列键（级别相合 / 上下文含上级名）。
 */
data class RankedCandidate(
    val place: ModernPlace,
    val score: Double,
    val reasons: List<ScoreReason>,
    val levelExact: Boolean,
    val contextParent: Boolean,
)

/**
 * 一次消歧的整体结论：裁决态、降序候选队列、首选（[ResolutionVerdict.None] 时为 null）。
 */
data class Resolution(
    val verdict: ResolutionVerdict,
    val ordered: List<RankedCandidate>,
    val best: ModernPlace?,
)

/**
 * 古今地名消歧器：候选逐条过 [PlaceScorer]，按「分值降 → 级别精确优先 → 上下文上级名优先」
 * 排序；三键仍并列则标歧义，带出前三个候选，不随意取一。
 *
 * 〔职责边界〕只在给定候选集内排序裁决；候选从哪里来、坐标就近补强归上层。纯函数，不改入参。
 */
class PlaceResolver(
    private val scorer: PlaceScorer = PlaceScorer(),
) {

    /** 并列候选最多随歧义结论带出的条数；超出部分留在队列里供翻页，不进首轮展示。 */
    val ambiguityCandidateLimit: Int = 3

    /**
     * 对 [mention] 在 [candidates] 内做对照消歧。
     */
    fun resolve(mention: PlaceMention, candidates: List<ModernPlace>): Resolution {
        if (candidates.isEmpty()) {
            return Resolution(ResolutionVerdict.None, emptyList(), null)
        }
        val ranked = candidates.map { candidate ->
            val result = scorer.score(mention, candidate)
            RankedCandidate(
                place = candidate,
                score = result.score,
                reasons = result.reasons,
                levelExact = hitOf(result.reasons, PlaceFeature.LEVEL),
                contextParent = hitOf(result.reasons, PlaceFeature.CONTEXT_PARENT),
            )
        }
        val ordered = ranked.sortedWith(
            compareByDescending<RankedCandidate> { it.score }
                .thenByDescending { it.levelExact }
                .thenByDescending { it.contextParent },
        )

        val top = ordered.first()
        if (top.score <= 0.0) {
            return Resolution(ResolutionVerdict.None, ordered, null)
        }
        val tied = ordered.size >= 2 && sameKey(top, ordered[1])
        return if (tied) {
            Resolution(
                verdict = ResolutionVerdict.Ambiguous,
                ordered = ordered.take(ambiguityCandidateLimit),
                best = top.place,
            )
        } else {
            Resolution(ResolutionVerdict.Unique, ordered, top.place)
        }
    }

    /** 三键全等才视为仍并列；分值 / 级别 / 上下文任一不同即由裁决键分开。 */
    private fun sameKey(a: RankedCandidate, b: RankedCandidate): Boolean =
        a.score == b.score && a.levelExact == b.levelExact && a.contextParent == b.contextParent

    private fun hitOf(reasons: List<ScoreReason>, feature: PlaceFeature): Boolean =
        reasons.firstOrNull { it.feature == feature }?.hit ?: false
}
