package io.legado.app.core.host.reviewpanel

import io.legado.app.core.host.reviewpanel.CONTENT_PLACEHOLDER
import io.legado.app.core.host.reviewpanel.Review
import io.legado.app.core.host.reviewpanel.ReviewEvent
import io.legado.app.core.host.reviewpanel.ReviewMark
import io.legado.app.core.host.reviewpanel.ReviewPanelStats
import io.legado.app.core.host.reviewpanel.ReviewStage
import io.legado.app.core.host.reviewpanel.ReviewState
import io.legado.app.core.host.reviewpanel.Sentiment

/**
 * 评论面板迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - stars 钳到 [1,5]，越界计 clamped；
 * - sentiment 由 stars 推导：≥4 POSITIVE、3 NEUTRAL、≤2 NEGATIVE，外部传入不一致以推导值为准，计 derived；
 * - filter 为 null 表示不过滤；
 * - sortByStars 时按 stars 降序，同星按 content 长度升序（确定性），计 ordered；
 * - content 为空用 [CONTENT_PLACEHOLDER] 占位，计 fallback；
 * - Ready / Degraded（有 clamped / derived / fallback）/ Empty / Failed 显式落态。
 *
 * 收口取舍：星级闭区间 [1,5]，端点等号原样接受、越界才钳并记 clamped；情感一律由星级推导覆盖外部传入，避免脏标签与星级脱节；空内容落占位并记 fallback；排序确定性按星级降序、同星正文长度升序；筛选 null 表示不过滤；有任一 clamped / derived / fallback 即 Degraded，全干净才 Ready。
 */
class ReviewPanelHost {

    /** 当前面板状态（不可变，外部只读）。 */
    var state: ReviewState = ReviewState(reviews = emptyList(), filter = null, sortByStars = false)
        private set

    /** 宿主显式状态。 */
    var stage: ReviewStage = ReviewStage.Empty
        private set

    /** Failed / 拒绝携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReviewMark = ReviewMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReviewPanelStats = ReviewPanelStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: ReviewEvent): ReviewState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReviewEvent.DataReady -> onDataReady(event.list)
            is ReviewEvent.DataMissing -> onDataMissing(event.reason)
            is ReviewEvent.SetFilter -> onSetFilter(event.sentiment)
            is ReviewEvent.SetSortByStars -> onSetSort(event.on)
            is ReviewEvent.Reset -> onReset()
        }
    }

    /** 当前筛选 + 排序后的可见评论；不改全量 reviews。 */
    fun visibleReviews(): List<Review> {
        val filtered = state.filter?.let { f -> state.reviews.filter { it.sentiment == f } } ?: state.reviews
        return if (state.sortByStars) {
            filtered.sortedWith(
                compareByDescending<Review> { it.stars }.thenBy { it.content.length },
            )
        } else {
            filtered
        }
    }

    private fun onDataReady(list: List<Review>): ReviewState {
        val normalized = mutableListOf<Review>()
        var clamped = 0
        var derived = 0
        var fallback = 0
        for (raw in list) {
            val clampedStars = raw.stars.coerceIn(1, 5)
            if (raw.stars != clampedStars) clamped += 1
            val derivedSentiment = derive(clampedStars)
            if (raw.sentiment != derivedSentiment) derived += 1
            val content = if (raw.content.isBlank()) CONTENT_PLACEHOLDER else raw.content
            if (raw.content.isBlank()) fallback += 1
            normalized.add(
                Review(
                    id = raw.id,
                    user = raw.user,
                    stars = clampedStars,
                    content = content,
                    sentiment = derivedSentiment,
                ),
            )
        }
        stats = stats.copy(
            clampedCount = stats.clampedCount + clamped,
            fallbackCount = stats.fallbackCount + fallback,
            derivedCount = stats.derivedCount + derived,
        )
        if (state.sortByStars) {
            stats = stats.copy(orderedCount = stats.orderedCount + 1)
        }
        state = state.copy(reviews = normalized)
        reason = null
        lastHint = null
        when {
            normalized.isEmpty() -> stage = ReviewStage.Empty
            clamped > 0 || derived > 0 || fallback > 0 -> stage = ReviewStage.Degraded
            else -> stage = ReviewStage.Ready
        }
        lastMark = when {
            clamped > 0 -> ReviewMark.CLAMPED
            derived > 0 -> ReviewMark.DERIVED
            fallback > 0 -> ReviewMark.FALLBACK
            else -> ReviewMark.PLAIN
        }
        return state
    }

    private fun onDataMissing(reason: String): ReviewState {
        lastHint = "DATA_MISSING"
        stage = if (state.reviews.isEmpty()) ReviewStage.Empty else ReviewStage.Failed
        this.reason = reason
        lastMark = ReviewMark.PLAIN
        return state
    }

    private fun onSetFilter(sentiment: Sentiment?): ReviewState {
        state = state.copy(filter = sentiment)
        lastMark = ReviewMark.PLAIN
        lastHint = null
        reason = null
        return state
    }

    private fun onSetSort(on: Boolean): ReviewState {
        state = state.copy(sortByStars = on)
        if (on) {
            stats = stats.copy(orderedCount = stats.orderedCount + 1)
        }
        lastMark = ReviewMark.PLAIN
        lastHint = null
        reason = null
        return state
    }

    private fun onReset(): ReviewState {
        state = ReviewState(reviews = emptyList(), filter = null, sortByStars = false)
        stage = ReviewStage.Empty
        reason = null
        lastMark = ReviewMark.PLAIN
        lastHint = null
        return state
    }

    /** 星级 → 情感倾向：≥4 好评、3 中评、≤2 差评。 */
    private fun derive(stars: Int): Sentiment = when {
        stars >= 4 -> Sentiment.POSITIVE
        stars == 3 -> Sentiment.NEUTRAL
        else -> Sentiment.NEGATIVE
    }
}
