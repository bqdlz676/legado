package io.legado.app.core.host.reviewpanel

import io.legado.app.core.host.reviewpanel.Review
import io.legado.app.core.host.reviewpanel.ReviewEvent
import io.legado.app.core.host.reviewpanel.ReviewMark
import io.legado.app.core.host.reviewpanel.ReviewPanelStats
import io.legado.app.core.host.reviewpanel.ReviewStage
import io.legado.app.core.host.reviewpanel.Sentiment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 评论面板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReviewPanelHostTest {

    private fun host() = ReviewPanelHost()

    private fun review(
        id: String,
        user: String,
        stars: Int,
        content: String,
        sentiment: Sentiment,
    ) = Review(id = id, user = user, stars = stars, content = content, sentiment = sentiment)

    @Test
    fun `fresh host starts in empty stage`() {
        val h = host()
        assertEquals(ReviewStage.Empty, h.stage)
        assertTrue(h.state.reviews.isEmpty())
        assertNull(h.state.filter)
    }

    @Test
    fun `data ready with three valid reviews lands ready`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(
                    review("r1", "甲", 5, "很完整", Sentiment.POSITIVE),
                    review("r2", "乙", 3, "尚可", Sentiment.NEUTRAL),
                    review("r3", "丙", 1, "失望", Sentiment.NEGATIVE),
                ),
            ),
        )
        assertEquals(ReviewStage.Ready, h.stage)
        assertEquals(3, h.state.reviews.size)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `star below range clamped to one and counts clamped`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(listOf(review("r1", "甲", 0, "短", Sentiment.NEGATIVE))),
        )
        assertEquals(1, h.state.reviews.first().stars)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReviewMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `star above range clamped to five`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(listOf(review("r1", "甲", 9, "短", Sentiment.POSITIVE))),
        )
        assertEquals(5, h.state.reviews.first().stars)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `inconsistent sentiment overridden by derived value`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(review("r1", "甲", 5, "五星好评", Sentiment.NEGATIVE)),
            ),
        )
        val normalized = h.state.reviews.first()
        assertEquals(Sentiment.POSITIVE, normalized.sentiment)
        assertEquals(1, h.stats.derivedCount)
        assertEquals(ReviewMark.DERIVED, h.lastMark)
    }

    @Test
    fun `derived sentiment follows star boundaries`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(
                    review("r1", "甲", 4, "四", Sentiment.NEUTRAL),
                    review("r2", "乙", 3, "三", Sentiment.NEUTRAL),
                    review("r3", "丙", 2, "二", Sentiment.NEGATIVE),
                ),
            ),
        )
        val byId = h.state.reviews.associateBy { it.id }
        assertEquals(Sentiment.POSITIVE, byId.getValue("r1").sentiment)
        assertEquals(Sentiment.NEUTRAL, byId.getValue("r2").sentiment)
        assertEquals(Sentiment.NEGATIVE, byId.getValue("r3").sentiment)
    }

    @Test
    fun `blank content falls back to placeholder and counts fallback`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(
                    review("r1", "甲", 4, "", Sentiment.POSITIVE),
                    review("r2", "乙", 3, "   ", Sentiment.NEUTRAL),
                    review("r3", "丙", 2, "有内容", Sentiment.NEGATIVE),
                ),
            ),
        )
        assertEquals(2, h.stats.fallbackCount)
        assertEquals("该读者未写内容", h.state.reviews.first { it.id == "r1" }.content)
        assertEquals("该读者未写内容", h.state.reviews.first { it.id == "r2" }.content)
        assertEquals("有内容", h.state.reviews.first { it.id == "r3" }.content)
    }

    @Test
    fun `null filter shows all while positive filter keeps positives only`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(
                    review("r1", "甲", 5, "赞", Sentiment.POSITIVE),
                    review("r2", "乙", 1, "差", Sentiment.NEGATIVE),
                ),
            ),
        )
        assertEquals(2, h.visibleReviews().size)
        h.dispatch(ReviewEvent.SetFilter(Sentiment.POSITIVE))
        assertEquals(1, h.visibleReviews().size)
        assertEquals(Sentiment.POSITIVE, h.visibleReviews().first().sentiment)
        h.dispatch(ReviewEvent.SetFilter(null))
        assertEquals(2, h.visibleReviews().size)
    }

    @Test
    fun `sort descending by stars then ascending by content length`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(
                    review("a", "甲", 5, "long-review-content", Sentiment.POSITIVE),
                    review("b", "乙", 5, "ok", Sentiment.POSITIVE),
                    review("c", "丙", 3, "middle", Sentiment.NEUTRAL),
                ),
            ),
        )
        h.dispatch(ReviewEvent.SetSortByStars(true))
        assertEquals(listOf("b", "a", "c"), h.visibleReviews().map { it.id })
        assertEquals(1, h.stats.orderedCount)
    }

    @Test
    fun `data ready while sorted counts ordered once`() {
        val h = host()
        h.dispatch(ReviewEvent.SetSortByStars(true))
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(review("r1", "甲", 4, "好", Sentiment.POSITIVE)),
            ),
        )
        assertEquals(2, h.stats.orderedCount)
    }

    @Test
    fun `data missing with existing reviews fails and keeps reviews`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(review("r1", "甲", 5, "赞", Sentiment.POSITIVE)),
            ),
        )
        h.dispatch(ReviewEvent.DataMissing("network down"))
        assertEquals(ReviewStage.Failed, h.stage)
        assertEquals(1, h.state.reviews.size)
        assertEquals("network down", h.reason)
    }

    @Test
    fun `data missing without reviews lands empty`() {
        val h = host()
        h.dispatch(ReviewEvent.DataMissing("offline"))
        assertEquals(ReviewStage.Empty, h.stage)
    }

    @Test
    fun `reset clears reviews filter and sort`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(review("r1", "甲", 5, "赞", Sentiment.POSITIVE)),
            ),
        )
        h.dispatch(ReviewEvent.SetFilter(Sentiment.POSITIVE))
        h.dispatch(ReviewEvent.SetSortByStars(true))
        h.dispatch(ReviewEvent.Reset)
        assertTrue(h.state.reviews.isEmpty())
        assertNull(h.state.filter)
        assertEquals(false, h.state.sortByStars)
        assertEquals(ReviewStage.Empty, h.stage)
    }

    @Test
    fun `mixed clamped and fallback degrades`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(
                    review("r1", "甲", 0, "", Sentiment.NEGATIVE),
                    review("r2", "乙", 3, "尚可", Sentiment.NEUTRAL),
                ),
            ),
        )
        assertEquals(ReviewStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.fallbackCount)
    }

    @Test
    fun `stats snapshot carries stable keys and empty is zero`() {
        val h = host()
        h.dispatch(
            ReviewEvent.DataReady(
                listOf(review("r1", "甲", 5, "赞", Sentiment.POSITIVE)),
            ),
        )
        val snap: Map<String, Int> = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["fallbackCount"])
        assertEquals(0, snap["derivedCount"])
        assertEquals(0, snap["orderedCount"])
        assertEquals(0, ReviewPanelStats.Empty.eventTotal)
        assertNull(h.reason)
    }

    @Test
    fun `star one stays valid at lower bound`() {
        val h = host()
        h.dispatch(ReviewEvent.DataReady(listOf(review("r1", "甲", 1, "差", Sentiment.NEGATIVE))))
        assertEquals(1, h.state.reviews.first().stars)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `star five stays valid at upper bound`() {
        val h = host()
        h.dispatch(ReviewEvent.DataReady(listOf(review("r1", "甲", 5, "赞", Sentiment.POSITIVE))))
        assertEquals(5, h.state.reviews.first().stars)
        assertEquals(0, h.stats.clampedCount)
    }
}
