package io.legado.app.core.host.readingcandle

import io.legado.app.core.host.readingcandle.ReadingcandleEvent
import io.legado.app.core.host.readingcandle.ReadingcandleHost
import io.legado.app.core.host.readingcandle.ReadingcandleMark
import io.legado.app.core.host.readingcandle.ReadingcandleStage
import io.legado.app.core.host.readingcandle.ReadingcandleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读数烛状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcandleHostTest {

    private fun hostWithTotal(n: Int): ReadingcandleHost {
        val h = ReadingcandleHost()
        h.dispatch(ReadingcandleEvent.SetTotal(n))
        return h
    }

    @Test
    fun `fresh host starts empty with full ratio and no nearly out`() {
        val h = ReadingcandleHost()
        assertEquals(ReadingcandleStage.Empty, h.stage)
        assertEquals(1f, h.state.remainingRatio, 1e-4f)
        assertFalse(h.state.nearlyOut)
    }

    @Test
    fun `positive total lands ready with full ratio`() {
        val h = hostWithTotal(60)
        assertEquals(ReadingcandleStage.Ready, h.stage)
        assertEquals(60, h.state.spec.totalMinutes)
        assertEquals(0, h.state.spec.burnedMinutes)
        assertEquals(1f, h.state.remainingRatio, 1e-4f)
        assertEquals(ReadingcandleMark.PLAIN, h.lastMark)
    }

    @Test
    fun `non positive total is rejected`() {
        val h = ReadingcandleHost()
        h.dispatch(ReadingcandleEvent.SetTotal(0))
        h.dispatch(ReadingcandleEvent.SetTotal(-5))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ReadingcandleMark.REJECTED, h.lastMark)
        assertEquals(ReadingcandleStage.Empty, h.stage)
    }

    @Test
    fun `positive burn lowers remaining ratio`() {
        val h = hostWithTotal(60)
        h.dispatch(ReadingcandleEvent.Burn(12))
        assertEquals(12, h.state.spec.burnedMinutes)
        assertEquals(0.8f, h.state.remainingRatio, 1e-4f)
        assertFalse(h.state.nearlyOut)
    }

    @Test
    fun `burn zero or negative is rejected`() {
        val h = hostWithTotal(60)
        h.dispatch(ReadingcandleEvent.Burn(0))
        h.dispatch(ReadingcandleEvent.Burn(-3))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.state.spec.burnedMinutes)
    }

    @Test
    fun `burn before total set is rejected`() {
        val h = ReadingcandleHost()
        h.dispatch(ReadingcandleEvent.Burn(10))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcandleStage.Empty, h.stage)
    }

    @Test
    fun `burn beyond remaining clamps burned to total and ratio to zero`() {
        val h = hostWithTotal(10)
        h.dispatch(ReadingcandleEvent.Burn(20))
        assertEquals(10, h.state.spec.burnedMinutes)
        assertEquals(0f, h.state.remainingRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        // 主件 `onBurn`（ReadingcandleHost.kt L39-44）：剩余比 0<0.1 先落 NEARLY，标记优先级高于 CLAMPED。
        assertEquals(ReadingcandleMark.NEARLY, h.lastMark)
    }

    @Test
    fun `nearly out turns on below ten percent and counts nearly`() {
        val h = hostWithTotal(60)
        h.dispatch(ReadingcandleEvent.Burn(55))
        assertTrue(h.state.nearlyOut)
        assertEquals(1, h.stats.nearlyCount)
        assertEquals(ReadingcandleMark.NEARLY, h.lastMark)
        assertEquals(ReadingcandleStage.Degraded, h.stage)
    }

    @Test
    fun `nearly not re-counted when total re-dispatched while still nearly out`() {
        val h = hostWithTotal(60)
        h.dispatch(ReadingcandleEvent.Burn(55))
        h.dispatch(ReadingcandleEvent.SetTotal(40))
        assertTrue(h.state.nearlyOut)
        assertEquals(1, h.stats.nearlyCount)
    }

    @Test
    fun `shrinking total clamps burned minutes down`() {
        val h = hostWithTotal(60)
        h.dispatch(ReadingcandleEvent.Burn(40))
        h.dispatch(ReadingcandleEvent.SetTotal(20))
        assertEquals(20, h.state.spec.burnedMinutes)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(0f, h.state.remainingRatio, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithTotal(60)
        h.dispatch(ReadingcandleEvent.Burn(30))
        h.dispatch(ReadingcandleEvent.Reset)
        assertEquals(ReadingcandleStage.Empty, h.stage)
        assertEquals(0, h.state.spec.burnedMinutes)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded flag clears only on reset`() {
        val h = hostWithTotal(60)
        h.dispatch(ReadingcandleEvent.Burn(55))
        assertEquals(ReadingcandleStage.Degraded, h.stage)
        h.dispatch(ReadingcandleEvent.Burn(1))
        assertEquals(ReadingcandleStage.Degraded, h.stage)
        h.dispatch(ReadingcandleEvent.Reset)
        assertEquals(ReadingcandleStage.Empty, h.stage)
    }

    @Test
    fun `remaining ratio stays within zero one after burning to the end`() {
        val h = hostWithTotal(10)
        h.dispatch(ReadingcandleEvent.Burn(10))
        assertTrue(h.state.remainingRatio >= 0f)
        assertTrue(h.state.remainingRatio <= 1f)
        h.dispatch(ReadingcandleEvent.Burn(40))
        assertTrue(h.state.remainingRatio >= 0f)
        assertTrue(h.state.remainingRatio <= 1f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithTotal(60)
        h.dispatch(ReadingcandleEvent.Burn(55))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertTrue((snap["nearlyCount"] ?: 0) >= 1)
        val emptySnap = ReadingcandleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = hostWithTotal(60)
        h.dispatch(ReadingcandleEvent.Burn(12))
        h.dispatch(ReadingcandleEvent.Burn(12))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `ratio exactly ten percent stays not nearly`() {
        val h = hostWithTotal(60)
        h.dispatch(ReadingcandleEvent.Burn(54))
        assertEquals(0.1f, h.state.remainingRatio, 1e-4f)
        assertFalse(h.state.nearlyOut)
        assertEquals(0, h.stats.nearlyCount)
    }
}
