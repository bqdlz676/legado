package io.legado.app.core.host.warmstat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 命中率统计纯 JVM 单测：逐条对照判据，断言均为具体值——改坏行为即变红。 */
class WarmstatHostTest {

    private fun sample(preheated: Int, hit: Int, issued: Int): WarmstatHost {
        val h = WarmstatHost()
        h.dispatch(WarmstatEvent.Sample(preheated, hit, issued, 3000L))
        return h
    }

    @Test
    fun `full hit yields max rate and qualified`() {
        val h = sample(10, 10, 10)
        assertEquals(1000, h.state.ratePerMille)
        assertTrue(h.state.qualified)
        assertEquals(WarmstatStage.Ready, h.stage)
        assertEquals(WarmstatMark.PLAIN, h.lastMark)
        assertEquals(1, h.stats.qualifiedCount)
    }

    @Test
    fun `threshold boundary exactly six hundred qualifies`() {
        val h = sample(6, 6, 10)
        assertEquals(600, h.state.ratePerMille)
        assertTrue(h.state.qualified)
        assertEquals(WarmstatStage.Ready, h.stage)
    }

    @Test
    fun `just below threshold degrades`() {
        val h = sample(5, 5, 10)
        assertEquals(500, h.state.ratePerMille)
        assertFalse(h.state.qualified)
        assertEquals(WarmstatStage.Degraded, h.stage)
        assertEquals(WarmstatMark.BELOW, h.lastMark)
        assertEquals(1, h.stats.belowCount)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `zero issued protects division by zero`() {
        val h = sample(0, 0, 0)
        assertEquals(0, h.state.ratePerMille)
        assertFalse(h.state.qualified)
        assertEquals(WarmstatStage.Empty, h.stage)
        assertEquals(WarmstatMark.ZERO, h.lastMark)
        assertEquals(1, h.stats.zeroCount)
    }

    @Test
    fun `negative hit enters failed`() {
        val h = WarmstatHost()
        h.dispatch(WarmstatEvent.Sample(2, -1, 5, 3000L))
        assertEquals(WarmstatStage.Failed, h.stage)
        assertEquals(WarmstatMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative issued enters failed`() {
        val h = WarmstatHost()
        h.dispatch(WarmstatEvent.Sample(2, 1, -4, 3000L))
        assertEquals(WarmstatStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative preheated enters failed`() {
        val h = WarmstatHost()
        h.dispatch(WarmstatEvent.Sample(-3, 1, 4, 3000L))
        assertEquals(WarmstatStage.Failed, h.stage)
        assertEquals(WarmstatMark.INVALID, h.lastMark)
    }

    @Test
    fun `hit greater than issued enters failed`() {
        val h = WarmstatHost()
        h.dispatch(WarmstatEvent.Sample(2, 6, 5, 3000L))
        assertEquals(WarmstatStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `integer division truncates toward zero`() {
        val h = sample(1, 1, 3)
        assertEquals(333, h.state.ratePerMille)
        assertFalse(h.state.qualified)
    }

    @Test
    fun `zero hit with positive issued rates zero and degrades`() {
        val h = sample(4, 0, 8)
        assertEquals(0, h.state.ratePerMille)
        assertFalse(h.state.qualified)
        assertEquals(WarmstatStage.Degraded, h.stage)
    }

    @Test
    fun `three tenths hit rate stays below threshold`() {
        val h = sample(3, 3, 10)
        assertEquals(300, h.state.ratePerMille)
        assertFalse(h.state.qualified)
    }

    @Test
    fun `reset returns to empty zero sample`() {
        val h = sample(10, 10, 10)
        h.dispatch(WarmstatEvent.Reset)
        assertEquals(WarmstatStage.Empty, h.stage)
        assertEquals(0, h.state.ratePerMille)
        assertFalse(h.state.qualified)
    }

    @Test
    fun `fresh host starts empty`() {
        val h = WarmstatHost()
        assertEquals(WarmstatStage.Empty, h.stage)
        assertEquals(0, h.state.preheated)
        assertEquals(0, h.state.hit)
        assertEquals(0, h.state.issued)
    }

    @Test
    fun `rate never exceeds max bound`() {
        val h = sample(100, 100, 100)
        assertTrue(h.state.ratePerMille <= WARMSTAT_MAX_RATE)
        assertEquals(WARMSTAT_MAX_RATE, h.state.ratePerMille)
    }

    @Test
    fun `injected nowMs is recorded without system clock`() {
        val h = WarmstatHost()
        h.dispatch(WarmstatEvent.Sample(1, 1, 2, 9090L))
        assertEquals(9090L, h.lastNowMs)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = sample(5, 4, 5)
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertFalse(h.state.reason.isNotEmpty())
    }

    @Test
    fun `threshold kept in state snapshot`() {
        val h = sample(8, 8, 10)
        assertEquals(WARMSTAT_THRESHOLD, h.state.threshold)
        assertTrue(h.state.qualified)
    }
}
