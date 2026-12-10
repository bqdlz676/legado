package io.legado.app.core.host.reviewscore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 评分聚合单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯内存状态，不读系统时钟、不触碰持久化。
 */
class ReviewscoreHostTest {

    private val nowMs: Long = 1_700_000_000_000L

    @Test
    fun `fresh host is empty with zero aggregate`() {
        val h = ReviewscoreHost()
        assertEquals(ReviewscoreStage.Empty, h.stage)
        assertEquals(0, h.state.count)
        assertEquals(0, h.state.sum)
        assertEquals(0, h.state.meanX10)
        assertEquals(List(5) { 0 }, h.state.buckets)
    }

    @Test
    fun `single five star yields mean fifty`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddStar(5, nowMs))
        assertEquals(1, h.state.count)
        assertEquals(5, h.state.sum)
        assertEquals(50, h.state.meanX10)
        assertEquals(1, h.state.buckets[4])
        assertEquals(ReviewscoreStage.Ready, h.stage)
    }

    @Test
    fun `three five stars average fifty`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddAll(listOf(5, 5, 5), nowMs))
        assertEquals(3, h.state.count)
        assertEquals(50, h.state.meanX10)
        assertEquals(3, h.state.buckets[4])
    }

    @Test
    fun `one and five average thirty`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddAll(listOf(1, 5), nowMs))
        assertEquals(2, h.state.count)
        assertEquals(6, h.state.sum)
        assertEquals(30, h.state.meanX10)
        assertEquals(1, h.state.buckets[0])
        assertEquals(1, h.state.buckets[4])
    }

    @Test
    fun `three two stars average twenty`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddAll(listOf(2, 2, 2), nowMs))
        assertEquals(20, h.state.meanX10)
        assertEquals(3, h.state.buckets[1])
    }

    @Test
    fun `mean is floored to integer tenths`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddAll(listOf(4, 4, 5), nowMs))
        assertEquals(13, h.state.sum)
        assertEquals(3, h.state.count)
        assertEquals(43, h.state.meanX10)
    }

    @Test
    fun `zero star is excluded and invalid`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddStar(0, nowMs))
        assertEquals(0, h.state.count)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ScoreMark.INVALID, h.lastMark)
        assertEquals(ReviewscoreStage.Empty, h.stage)
    }

    @Test
    fun `six star is excluded and invalid`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddStar(6, nowMs))
        assertEquals(0, h.state.count)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative star is excluded`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddStar(-4, nowMs))
        assertEquals(0, h.state.count)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `mixed batch keeps only valid stars`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddAll(listOf(3, 7, 2, -1, 4), nowMs))
        assertEquals(3, h.state.count)
        assertEquals(9, h.state.sum)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(ScoreMark.MIXED, h.lastMark)
        assertEquals(ReviewscoreStage.Degraded, h.stage)
    }

    @Test
    fun `bucket index maps star one to zero`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddStar(1, nowMs))
        h.dispatch(ReviewscoreEvent.AddStar(2, nowMs))
        assertEquals(1, h.state.buckets[0])
        assertEquals(1, h.state.buckets[1])
        assertEquals(0, h.state.buckets[2])
    }

    @Test
    fun `empty batch leaves aggregate untouched`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddAll(emptyList(), nowMs))
        assertEquals(0, h.state.count)
        assertEquals(0, h.state.meanX10)
        assertEquals(1, h.stats.batchCount)
        assertEquals(ReviewscoreStage.Empty, h.stage)
    }

    @Test
    fun `reset clears aggregate but keeps accepted stats`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddAll(listOf(5, 4), nowMs))
        h.dispatch(ReviewscoreEvent.Reset)
        assertEquals(0, h.state.count)
        assertEquals(0, h.state.meanX10)
        assertEquals(2, h.stats.acceptedCount)
        assertEquals(1, h.stats.resetCount)
        assertEquals(ScoreMark.RESET, h.lastMark)
        assertEquals(ReviewscoreStage.Empty, h.stage)
    }

    @Test
    fun `degraded after invalid not downgraded by later valid`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddStar(9, nowMs))
        h.dispatch(ReviewscoreEvent.AddStar(5, nowMs))
        assertEquals(ReviewscoreStage.Degraded, h.stage)
        assertEquals(1, h.state.count)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddStar(4, nowMs))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["acceptedCount"])
        assertEquals(0, snap["invalidCount"])
        assertFalse(h.stats.snapshot().isEmpty())
    }

    @Test
    fun `lower boundary star one is accepted without invalid`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddStar(1, nowMs))
        assertEquals(1, h.state.count)
        assertEquals(1, h.state.sum)
        assertEquals(10, h.state.meanX10)
        assertEquals(0, h.stats.invalidCount)
        assertEquals(ReviewscoreStage.Ready, h.stage)
    }

    @Test
    fun `mean tenths floors at non-divisible boundary`() {
        val h = ReviewscoreHost()
        h.dispatch(ReviewscoreEvent.AddAll(listOf(3, 3, 4), nowMs))
        assertEquals(3, h.state.count)
        assertEquals(10, h.state.sum)
        assertEquals(33, h.state.meanX10)
    }
}
