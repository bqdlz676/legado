package io.legado.app.core.host.wavedamp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 衰减传播单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 周期 1000 毫秒；相位、衰减振幅、峰高、静止标记均按整数口径与查表取值。
 */
class WavedampHostTest {

    private fun host() = WavedampHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.currentPhase)
        assertEquals(0, h.state.decayedAmplitude)
        assertEquals(0, h.state.crestHeight)
        assertFalse(h.state.staticFlag)
        assertEquals(WavedampStage.Empty, h.stage)
        assertEquals(WavedampMark.PLAIN, h.lastMark)
    }

    @Test
    fun `fresh pulse stays ready at initial phase`() {
        val h = host()
        h.propagate(nowMs = 0L, initialPhase = 30, initialAmplitude = 80, periodMs = 1000L, decayPerCycle = 5)
        assertEquals(0, h.state.completedCycles)
        assertEquals(30, h.state.currentPhase)
        assertEquals(80, h.state.decayedAmplitude)
        assertEquals(40, h.state.crestHeight)
        assertFalse(h.state.staticFlag)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(WavedampStage.Ready, h.stage)
    }

    @Test
    fun `one completed cycle decays amplitude`() {
        val h = host()
        h.propagate(nowMs = 1000L, initialPhase = 30, initialAmplitude = 80, periodMs = 1000L, decayPerCycle = 5)
        assertEquals(1, h.state.completedCycles)
        assertEquals(30, h.state.currentPhase)
        assertEquals(75, h.state.decayedAmplitude)
        assertEquals(37, h.state.crestHeight)
    }

    @Test
    fun `half cycle lands phase one hundred eighty`() {
        val h = host()
        h.propagate(nowMs = 500L, initialPhase = 0, initialAmplitude = 80, periodMs = 1000L, decayPerCycle = 0)
        assertEquals(180, h.state.currentPhase)
        assertEquals(80, h.state.decayedAmplitude)
        assertEquals(0, h.state.crestHeight)
        assertFalse(h.state.staticFlag)
    }

    @Test
    fun `phase wraps past three sixty`() {
        val h = host()
        h.propagate(nowMs = 1200L, initialPhase = 350, initialAmplitude = 80, periodMs = 1000L, decayPerCycle = 5)
        assertEquals(1, h.state.completedCycles)
        assertEquals(62, h.state.currentPhase)
        assertEquals(75, h.state.decayedAmplitude)
        assertEquals(65, h.state.crestHeight)
    }

    @Test
    fun `static threshold two marks degraded`() {
        val h = host()
        h.propagate(nowMs = 0L, initialPhase = 30, initialAmplitude = 2, periodMs = 1000L, decayPerCycle = 0)
        assertEquals(2, h.state.decayedAmplitude)
        assertTrue(h.state.staticFlag)
        assertEquals(WavedampMark.DEGRADED, h.lastMark)
        assertEquals("static", h.lastHint)
        assertEquals(WavedampStage.Degraded, h.stage)
    }

    @Test
    fun `decay down to zero is static`() {
        val h = host()
        h.propagate(nowMs = 2000L, initialPhase = 30, initialAmplitude = 10, periodMs = 1000L, decayPerCycle = 5)
        assertEquals(2, h.state.completedCycles)
        assertEquals(0, h.state.decayedAmplitude)
        assertTrue(h.state.staticFlag)
    }

    @Test
    fun `amplitude three stays above threshold`() {
        val h = host()
        h.propagate(nowMs = 0L, initialPhase = 30, initialAmplitude = 3, periodMs = 1000L, decayPerCycle = 0)
        assertEquals(3, h.state.decayedAmplitude)
        assertFalse(h.state.staticFlag)
        assertEquals(WavedampStage.Ready, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.propagate(nowMs = -1L, initialPhase = 30, initialAmplitude = 80, periodMs = 1000L, decayPerCycle = 5)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(WavedampMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(WavedampStage.Failed, h.stage)
    }

    @Test
    fun `zero period fails invalid`() {
        val h = host()
        h.propagate(nowMs = 0L, initialPhase = 30, initialAmplitude = 80, periodMs = 0L, decayPerCycle = 5)
        assertEquals(WavedampMark.INVALID, h.lastMark)
        assertEquals("non-positive-period", h.lastHint)
        assertEquals(WavedampStage.Failed, h.stage)
    }

    @Test
    fun `negative period fails invalid`() {
        val h = host()
        h.propagate(nowMs = 0L, initialPhase = 30, initialAmplitude = 80, periodMs = -1L, decayPerCycle = 5)
        assertEquals(WavedampStage.Failed, h.stage)
        assertEquals("period must be positive", h.reason)
    }

    @Test
    fun `negative amplitude fails invalid`() {
        val h = host()
        h.propagate(nowMs = 0L, initialPhase = 30, initialAmplitude = -1, periodMs = 1000L, decayPerCycle = 5)
        assertEquals(WavedampMark.INVALID, h.lastMark)
        assertEquals("negative-amplitude", h.lastHint)
        assertEquals(WavedampStage.Failed, h.stage)
    }

    @Test
    fun `negative decay fails invalid`() {
        val h = host()
        h.propagate(nowMs = 0L, initialPhase = 30, initialAmplitude = 80, periodMs = 1000L, decayPerCycle = -1)
        assertEquals(WavedampMark.INVALID, h.lastMark)
        assertEquals("negative-decay", h.lastHint)
        assertEquals(WavedampStage.Failed, h.stage)
    }

    @Test
    fun `negative initial phase normalizes to three hundred thirty`() {
        val h = host()
        h.propagate(nowMs = 0L, initialPhase = -30, initialAmplitude = 80, periodMs = 1000L, decayPerCycle = 0)
        assertEquals(330, h.state.currentPhase)
        assertEquals(40, h.state.crestHeight)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        // eventTotal 仅在 dispatch 内 +1（Host.kt:45）；走公开 propagate 绕过 dispatch 不计 eventTotal，故改走 Propagate 事件。
        h.dispatch(WavedampEvent.Propagate(nowMs = 0L, initialPhase = 30, initialAmplitude = 80, periodMs = 1000L, decayPerCycle = 5))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.propagate(nowMs = 0L, initialPhase = 30, initialAmplitude = 80, periodMs = 1000L, decayPerCycle = 5)
        h.dispatch(WavedampEvent.Reset)
        assertEquals("", h.state.copyKey)
        assertEquals(0, h.state.currentPhase)
        assertEquals(WavedampStage.Empty, h.stage)
        // onReset 仅复位面孔/阶段，累计统计留存不清零；propagate 非静态路径 finishedCount=1（Host.kt:110,136）。
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `propagate event through dispatch`() {
        val h = host()
        h.dispatch(WavedampEvent.Propagate(nowMs = 0L, initialPhase = 30, initialAmplitude = 80, periodMs = 1000L, decayPerCycle = 5))
        assertEquals(30, h.state.currentPhase)
        assertEquals(WavedampStage.Ready, h.stage)
        assertEquals(1, h.stats.eventTotal)
    }
}
