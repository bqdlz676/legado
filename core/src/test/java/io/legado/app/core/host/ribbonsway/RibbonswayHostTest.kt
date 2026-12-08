package io.legado.app.core.host.ribbonsway

import io.legado.app.core.host.ribbonsway.RibbonswayEvent
import io.legado.app.core.host.ribbonsway.RibbonswayHost
import io.legado.app.core.host.ribbonsway.RibbonswayStage
import io.legado.app.core.host.ribbonsway.RibbonswayStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 丝带摆动阻尼单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RibbonswayHostTest {

    private val period = 1000L

    @Test
    fun `fresh host starts empty and still`() {
        val h = RibbonswayHost()
        assertEquals(RibbonswayStage.Empty, h.stage)
        assertEquals(0, h.state.currentAngle)
        assertEquals(0, h.state.angularVelocity)
        assertTrue(h.state.static)
    }

    @Test
    fun `zero amplitude yields empty still snapshot`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 0L, amplitude = 0, damping = 0, periodMs = period))
        assertEquals(RibbonswayStage.Empty, h.stage)
        assertTrue(h.state.static)
        assertEquals(0, h.state.currentAngle)
    }

    @Test
    fun `non positive period enters failed`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 0L, amplitude = 60, damping = 0, periodMs = 0L))
        assertEquals(RibbonswayStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative amplitude enters failed`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 0L, amplitude = -5, damping = 0, periodMs = period))
        assertEquals(RibbonswayStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative damping enters failed`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 0L, amplitude = 60, damping = -1, periodMs = period))
        assertEquals(RibbonswayStage.Failed, h.stage)
    }

    @Test
    fun `damping above hundred enters failed`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 0L, amplitude = 60, damping = 101, periodMs = period))
        assertEquals(RibbonswayStage.Failed, h.stage)
    }

    @Test
    fun `elapsed before start degrades and stays still`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 100L, nowMs = 50L, amplitude = 60, damping = 0, periodMs = period))
        assertEquals(RibbonswayStage.Degraded, h.stage)
        assertEquals(-50L, h.state.elapsedMs)
        assertEquals(0, h.state.currentAngle)
        assertEquals(0, h.state.angularVelocity)
        assertTrue(h.state.static)
    }

    @Test
    fun `phase zero reports full velocity and zero angle`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 0L, amplitude = 60, damping = 0, periodMs = period))
        assertEquals(RibbonswayStage.Ready, h.stage)
        assertEquals(0, h.state.currentAngle)
        assertEquals(60, h.state.angularVelocity)
        assertFalse(h.state.static)
    }

    @Test
    fun `phase ninety reports full angle and zero velocity`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 250L, amplitude = 60, damping = 0, periodMs = period))
        assertEquals(60, h.state.currentAngle)
        assertEquals(0, h.state.angularVelocity)
        assertFalse(h.state.static)
    }

    @Test
    fun `phase one eighty reports negative velocity`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 500L, amplitude = 60, damping = 0, periodMs = period))
        assertEquals(0, h.state.currentAngle)
        assertEquals(-60, h.state.angularVelocity)
    }

    @Test
    fun `phase two seventy reports negative angle`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 750L, amplitude = 60, damping = 0, periodMs = period))
        assertEquals(-60, h.state.currentAngle)
        assertEquals(0, h.state.angularVelocity)
    }

    @Test
    fun `damping halves amplitude each elapsed period`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 2000L, amplitude = 100, damping = 50, periodMs = period))
        assertEquals(0, h.state.currentAngle)
        assertEquals(25, h.state.angularVelocity)
    }

    @Test
    fun `heavy damping settles to still within one period`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 1000L, amplitude = 10, damping = 100, periodMs = period))
        assertEquals(0, h.state.currentAngle)
        assertEquals(0, h.state.angularVelocity)
        assertTrue(h.state.static)
    }

    @Test
    fun `large swing is not marked still`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 250L, amplitude = 100, damping = 0, periodMs = period))
        assertEquals(100, h.state.currentAngle)
        assertFalse(h.state.static)
    }

    @Test
    fun `failed host rejects later events`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 0L, amplitude = -1, damping = 0, periodMs = period))
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 0L, amplitude = 60, damping = 0, periodMs = period))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `repeated identical assessment is idempotent`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 250L, amplitude = 60, damping = 0, periodMs = period))
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 250L, amplitude = 60, damping = 0, periodMs = period))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.assessedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 250L, amplitude = 60, damping = 0, periodMs = period))
        h.dispatch(RibbonswayEvent.Reset)
        assertEquals(RibbonswayStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = RibbonswayHost()
        h.dispatch(RibbonswayEvent.Assess(startMs = 0L, nowMs = 250L, amplitude = 60, damping = 0, periodMs = period))
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["eventTotal"])
        assertEquals(1L, snap["assessedCount"])
        assertEquals(1L, snap["successCount"])
        assertEquals(250L, snap["lastStamp"])
        val emptySnap = RibbonswayStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }
}
