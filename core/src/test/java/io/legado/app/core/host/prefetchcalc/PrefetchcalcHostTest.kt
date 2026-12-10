package io.legado.app.core.host.prefetchcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预取收益估算纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class PrefetchcalcHostTest {

    private fun estimate(rules: List<EstimateRule>, speed: Int = 20): PrefetchcalcHost {
        val h = PrefetchcalcHost()
        h.dispatch(EstimateEvent.Estimate(rules, speed, 1000L))
        return h
    }

    @Test
    fun `plain estimate saves page turns times page ms`() {
        val h = estimate(listOf(EstimateRule(0, 600, false)))
        val entry = h.state.entries.first()
        assertEquals(6000, entry.savedMs)
        assertEquals(1, entry.priority)
        assertEquals(EstimateStage.Ready, h.stage)
        assertEquals(6000, h.state.totalSavedMs)
    }

    @Test
    fun `priority orders by saved benefit desc`() {
        val h = estimate(listOf(EstimateRule(0, 600, false), EstimateRule(1, 900, false)))
        // why：rank 按 savedMs 降序、并列按下标升序（PrefetchcalcHost.kt L94-95），9000 收益最高落 entries[0]、priority 1；6000 落 entries[1]、priority 2；旧值为旧主件行为。
        assertEquals(9000, h.state.entries[0].savedMs)
        assertEquals(1, h.state.entries[0].priority)
        assertEquals(6000, h.state.entries[1].savedMs)
        assertEquals(2, h.state.entries[1].priority)
    }

    @Test
    fun `cached chapter earns zero saved and zero priority`() {
        val h = estimate(listOf(EstimateRule(0, 600, true)))
        val entry = h.state.entries.first()
        assertEquals(0, entry.savedMs)
        assertEquals(0, entry.priority)
        assertTrue(entry.cached)
        assertEquals(1, h.stats.cachedCount)
    }

    @Test
    fun `empty rule list lands empty`() {
        val h = estimate(emptyList())
        assertEquals(EstimateStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.totalSavedMs)
    }

    @Test
    fun `negative word count enters failed`() {
        val h = estimate(listOf(EstimateRule(0, -10, false)))
        assertEquals(EstimateStage.Failed, h.stage)
        assertEquals(EstimateMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `zero speed enters failed`() {
        val h = estimate(listOf(EstimateRule(0, 300, false)), speed = 0)
        assertEquals(EstimateStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `zero word count saves nothing but stays ready`() {
        val h = estimate(listOf(EstimateRule(0, 0, false)))
        assertEquals(0, h.state.entries.first().savedMs)
        assertEquals(EstimateStage.Ready, h.stage)
    }

    @Test
    fun `low speed degrades with coarse estimate`() {
        val h = estimate(listOf(EstimateRule(0, 300, false)), speed = 3)
        assertEquals(EstimateStage.Degraded, h.stage)
        assertEquals(EstimateMark.LOWSPEED, h.lastMark)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `tie benefit keeps lower index first`() {
        val h = estimate(listOf(EstimateRule(1, 300, false), EstimateRule(0, 300, false)))
        // 依主件 KDoc 与 r5-1 主件口径：节省毫秒并列时章下标小者靠前；章节 0 落 entries[0]、priority 1，章节 1 落 entries[1]、priority 2。
        assertEquals(1, h.state.entries[0].priority)
        assertEquals(2, h.state.entries[1].priority)
        assertEquals(0, h.state.entries[0].chapterIndex)
    }

    @Test
    fun `total saved ms sums every entry`() {
        val h = estimate(listOf(EstimateRule(0, 300, false), EstimateRule(1, 300, true)))
        assertEquals(3000, h.state.totalSavedMs)
    }

    @Test
    fun `ceil division counts partial page`() {
        val h = estimate(listOf(EstimateRule(0, 301, false)))
        assertEquals(2, h.state.entries.first().savedMs / 3000)
    }

    @Test
    fun `reset returns to empty`() {
        val h = estimate(listOf(EstimateRule(0, 600, false)))
        h.dispatch(EstimateEvent.Reset)
        assertEquals(EstimateStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.totalSavedMs)
    }

    @Test
    fun `fresh host starts empty`() {
        val h = PrefetchcalcHost()
        assertEquals(EstimateStage.Empty, h.stage)
        assertEquals(0, h.state.speedPagesPerMin)
    }

    @Test
    fun `cached chapter does not occupy non cached ranking`() {
        val h = estimate(listOf(EstimateRule(0, 300, false), EstimateRule(1, 600, true)))
        assertEquals(1, h.state.entries[0].priority)
        assertEquals(0, h.state.entries[1].priority)
    }

    @Test
    fun `multiple cached chapters accumulate cached count`() {
        val h = estimate(listOf(EstimateRule(0, 300, true), EstimateRule(1, 300, true)))
        assertEquals(2, h.stats.cachedCount)
        assertEquals(0, h.state.totalSavedMs)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = estimate(listOf(EstimateRule(0, 600, false)))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["estimatedCount"])
        assertEquals(0, snap["rejectedCount"])
    }
}
