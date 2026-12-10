package io.legado.app.core.host.pomecount

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石榴纹果数排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PomecountHostTest {

    private fun host() = PomecountHost()

    private fun inspect(h: PomecountHost, count: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(CountEvent.Inspect(fruitCount = count, width = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(CountReason.READY, h.state.reason)
        assertEquals(CountStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `valid inputs resolve ready with ready keys`() {
        val h = host()
        inspect(h, 5, 100)
        assertTrue(h.state.resolved)
        assertEquals(CountReason.READY, h.state.reason)
        assertEquals("pomecount-ready", h.state.messageKey)
        assertEquals("pomecount-advice-none", h.state.adviceKey)
        assertEquals(CountMark.READY, h.lastMark)
        assertEquals(CountStage.Ready, h.stage)
    }

    @Test
    fun `even split spacing no leftover`() {
        val h = host()
        inspect(h, 5, 100)
        assertEquals(20, h.state.spacing)
        assertEquals(0, h.state.leftover)
        assertFalse(h.state.needReduce)
    }

    @Test
    fun `remainder kept as leftover`() {
        val h = host()
        inspect(h, 5, 103)
        assertEquals(20, h.state.spacing)
        assertEquals(3, h.state.leftover)
    }

    @Test
    fun `single fruit takes whole width`() {
        val h = host()
        inspect(h, 1, 80)
        assertEquals(80, h.state.spacing)
        assertEquals(0, h.state.leftover)
        assertFalse(h.state.needReduce)
    }

    @Test
    fun `crowded when spacing below six`() {
        val h = host()
        inspect(h, 20, 100)
        assertEquals(5, h.state.spacing)
        assertEquals(0, h.state.leftover)
        assertTrue(h.state.needReduce)
        assertEquals(CountReason.CROWDED, h.state.reason)
        assertEquals(CountMark.CROWDED, h.lastMark)
        assertEquals(CountStage.Degraded, h.stage)
        assertEquals("pomecount-crowded", h.state.messageKey)
        assertEquals("pomecount-advice-reduce-fruit", h.state.adviceKey)
    }

    @Test
    fun `spacing six boundary not crowded`() {
        val h = host()
        inspect(h, 10, 60)
        assertEquals(6, h.state.spacing)
        assertFalse(h.state.needReduce)
        assertEquals(CountStage.Ready, h.stage)
    }

    @Test
    fun `zero fruit count reports empty zero`() {
        val h = host()
        inspect(h, 0, 100)
        assertFalse(h.state.resolved)
        assertEquals(CountReason.EMPTY_ZERO, h.state.reason)
        assertEquals("pomecount-empty-zero", h.state.messageKey)
        assertEquals("pomecount-advice-set-count", h.state.adviceKey)
        assertEquals(CountMark.EMPTY_ZERO, h.lastMark)
        assertEquals(CountStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero width reports empty zero`() {
        val h = host()
        inspect(h, 5, 0)
        assertEquals(CountReason.EMPTY_ZERO, h.state.reason)
        assertEquals(CountMark.EMPTY_ZERO, h.lastMark)
        assertEquals(CountStage.Empty, h.stage)
    }

    @Test
    fun `negative fruit count fails`() {
        val h = host()
        inspect(h, -1, 100)
        assertEquals(CountMark.INVALID, h.lastMark)
        assertEquals("pomecount-invalid-input", h.lastHint)
        assertEquals(CountStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 5, -10)
        assertEquals(CountStage.Failed, h.stage)
        assertEquals(CountMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 5, 100)
        h.dispatch(CountEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(CountStage.Empty, h.stage)
        assertEquals(CountMark.READY, h.lastMark)
    }

    @Test
    fun `stats accumulate across inspects`() {
        val h = host()
        inspect(h, 20, 100)
        inspect(h, 0, 100)
        inspect(h, 5, 100)
        assertEquals(1, h.stats.crowdedCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.readyCount)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 5, 100)
        inspect(h, -3, -2)
        assertTrue(h.state.resolved)
        assertEquals(5, h.state.fruitCount)
        assertEquals(100, h.state.width)
        assertEquals(CountStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 5, 100)
        inspect(h, 0, 100)
        h.dispatch(CountEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `stats snapshot on ready carries stable keys`() {
        val h = host()
        inspect(h, 5, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["crowdedCount"])
    }
}
