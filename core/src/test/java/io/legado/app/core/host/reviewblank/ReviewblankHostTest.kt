package io.legado.app.core.host.reviewblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 空态裁决单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯内存状态，不读系统时钟、不触碰持久化。
 */
class ReviewblankHostTest {

    private val nowMs: Long = 1_700_000_000_000L

    @Test
    fun `fresh host starts empty default`() {
        val h = ReviewblankHost()
        assertEquals(ReviewblankStage.Empty, h.stage)
        assertEquals("", h.state.copyKey)
        assertEquals(BlankSuggestion.NONE, h.state.suggestion)
    }

    @Test
    fun `no reviews gives none copy and write first suggestion`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(0, 0, true, nowMs))
        assertEquals(BlankCase.NO_REVIEW, h.state.case)
        assertEquals("review.blank.none", h.state.copyKey)
        assertEquals(BlankSuggestion.WRITE_FIRST, h.state.suggestion)
        assertEquals(ReviewblankStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `few ratings gives low rating copy and rate suggestion`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(2, 2, true, nowMs))
        assertEquals(BlankCase.LOW_RATING, h.state.case)
        assertEquals("review.blank.lowRating", h.state.copyKey)
        assertEquals(BlankSuggestion.RATE_NOW, h.state.suggestion)
        assertEquals(ReviewblankStage.Degraded, h.stage)
        assertEquals(1, h.stats.lowRatingCount)
    }

    @Test
    fun `offline gives network copy and retry suggestion failed`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(5, 5, false, nowMs))
        assertEquals(BlankCase.OFFLINE, h.state.case)
        assertEquals("review.blank.network", h.state.copyKey)
        assertEquals(BlankSuggestion.RETRY, h.state.suggestion)
        assertEquals(ReviewblankStage.Failed, h.stage)
        assertEquals(1, h.stats.offlineCount)
    }

    @Test
    fun `enough data reaches ready state`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(4, 3, true, nowMs))
        assertEquals(BlankCase.READY, h.state.case)
        assertEquals("review.blank.ready", h.state.copyKey)
        assertEquals(BlankSuggestion.NONE, h.state.suggestion)
        assertEquals(ReviewblankStage.Ready, h.stage)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `rating count at minimum threshold is ready`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(3, 3, true, nowMs))
        assertEquals(BlankCase.READY, h.state.case)
        assertEquals(ReviewblankStage.Ready, h.stage)
    }

    @Test
    fun `rating count one below minimum is low rating`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(3, 2, true, nowMs))
        assertEquals(BlankCase.LOW_RATING, h.state.case)
        assertEquals(ReviewblankStage.Degraded, h.stage)
    }

    @Test
    fun `negative review count clamps to zero and invalid`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(-6, 1, true, nowMs))
        assertEquals(BlankCase.NO_REVIEW, h.state.case)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative rating count clamps to zero and invalid`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(3, -2, true, nowMs))
        assertEquals(BlankCase.LOW_RATING, h.state.case)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `offline overrides no review empty state`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(0, 0, false, nowMs))
        assertEquals(BlankCase.OFFLINE, h.state.case)
        assertEquals(ReviewblankStage.Failed, h.stage)
    }

    @Test
    fun `no review outranks high rating count`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(0, 5, true, nowMs))
        assertEquals(BlankCase.NO_REVIEW, h.state.case)
        assertEquals(ReviewblankStage.Empty, h.stage)
    }

    @Test
    fun `reset restores default but keeps cumulative stats`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(4, 3, true, nowMs))
        h.dispatch(ReviewblankEvent.Reset)
        assertEquals(ReviewblankStage.Empty, h.stage)
        assertEquals("", h.state.copyKey)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.resetCount)
    }

    @Test
    fun `copy keys match every case`() {
        val h1 = ReviewblankHost()
        h1.dispatch(ReviewblankEvent.Evaluate(0, 0, true, nowMs))
        assertEquals("review.blank.none", h1.state.copyKey)

        val h2 = ReviewblankHost()
        h2.dispatch(ReviewblankEvent.Evaluate(1, 1, true, nowMs))
        assertEquals("review.blank.lowRating", h2.state.copyKey)

        val h3 = ReviewblankHost()
        h3.dispatch(ReviewblankEvent.Evaluate(1, 1, false, nowMs))
        assertEquals("review.blank.network", h3.state.copyKey)

        val h4 = ReviewblankHost()
        h4.dispatch(ReviewblankEvent.Evaluate(1, 3, true, nowMs))
        assertEquals("review.blank.ready", h4.state.copyKey)
    }

    @Test
    fun `ready suggestion carries no action`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(6, 4, true, nowMs))
        assertEquals(BlankSuggestion.NONE, h.state.suggestion)
        assertFalse(h.state.copyKey.isEmpty())
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(1, 3, true, nowMs))
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["offlineCount"])
        assertFalse(h.stats.snapshot().isEmpty())
    }

    @Test
    fun `zero rating count stays valid at lower bound`() {
        val h = ReviewblankHost()
        h.dispatch(ReviewblankEvent.Evaluate(2, 0, true, nowMs))
        assertEquals(BlankCase.LOW_RATING, h.state.case)
        assertEquals(0, h.stats.invalidCount)
    }
}
