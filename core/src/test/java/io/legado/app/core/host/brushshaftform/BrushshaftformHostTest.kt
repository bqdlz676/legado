package io.legado.app.core.host.brushshaftform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * 笔杆形制纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BrushshaftformHostTest {

    private fun host() = BrushshaftformHost()

    private fun inspect(h: BrushshaftformHost, shaft: Double, diameter: Double, tip: Double, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(shaftLength = shaft, shaftDiameter = diameter, tipLength = tip, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal dimensions resolve ready`() {
        val h = host()
        inspect(h, 180.0, 10.0, 25.0)
        assertTrue(h.state.resolved)
        assertEquals(180.0, h.state.shaftLength, 0.0)
        assertEquals(10.0, h.state.shaftDiameter, 0.0)
        assertEquals(25.0, h.state.tipLength, 0.0)
        assertEquals(72.0, h.state.gripLength, 0.0)
        assertEquals(2.5, h.state.tipTaper, 0.0)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("brushshaftform-ready", h.state.messageKey)
        assertEquals("brushshaftform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `ink capacity follows cone volume`() {
        val h = host()
        inspect(h, 180.0, 10.0, 25.0)
        val expected = PI / 3.0 * 5.0 * 5.0 * 25.0
        assertEquals(expected, h.state.inkCapacity, 1e-9)
    }

    @Test
    fun `boundary minimum dimensions stay ready`() {
        val h = host()
        inspect(h, 50.0, 4.0, 5.0)
        assertTrue(h.state.resolved)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(20.0, h.state.gripLength, 0.0)
        assertEquals(1.25, h.state.tipTaper, 0.0)
    }

    @Test
    fun `boundary maximum dimensions stay ready`() {
        val h = host()
        inspect(h, 300.0, 30.0, 80.0)
        assertTrue(h.state.resolved)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(120.0, h.state.gripLength, 0.0)
        assertEquals(80.0 / 30.0, h.state.tipTaper, 1e-9)
    }

    @Test
    fun `oversize shaft degrades without throwing`() {
        val h = host()
        inspect(h, 400.0, 10.0, 25.0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.OUT_OF_RANGE, h.state.reason)
        assertEquals(FormMark.OUT_OF_RANGE, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(5, h.state.reasonCode)
        assertEquals(1, h.stats.outOfRangeCount)
    }

    @Test
    fun `undersize tip degrades`() {
        val h = host()
        inspect(h, 180.0, 10.0, 1.0)
        assertEquals(FormReason.OUT_OF_RANGE, h.state.reason)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `shaft zero reports empty without division`() {
        val h = host()
        inspect(h, 0.0, 10.0, 25.0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.SHAFT_ZERO, h.state.reason)
        assertEquals("brushshaftform-shaft-zero", h.state.messageKey)
        assertEquals("brushshaftform-advice-set-shaft", h.state.adviceKey)
        assertEquals(1, h.state.reasonCode)
        assertEquals(0.0, h.state.tipTaper, 0.0)
        assertEquals(FormMark.SHAFT_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.zeroShaftCount)
    }

    @Test
    fun `diameter zero guards divide by zero`() {
        val h = host()
        inspect(h, 180.0, 0.0, 25.0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("brushshaftform-diameter-zero", h.state.messageKey)
        assertEquals(2, h.state.reasonCode)
        assertEquals(0.0, h.state.tipTaper, 0.0)
        assertEquals(FormMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.zeroDiameterCount)
    }

    @Test
    fun `negative shaft fails`() {
        val h = host()
        inspect(h, -1.0, 10.0, 25.0)
        assertFalse(h.state.resolved)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(3, h.state.reasonCode)
        assertEquals("brushshaftform-invalid-negative", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 180.0, -2.0, 25.0)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(3, h.state.reasonCode)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `nan parameter fails deterministically`() {
        val h = host()
        inspect(h, Double.NaN, 10.0, 25.0)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(4, h.state.reasonCode)
        assertEquals("brushshaftform-invalid-nan", h.lastHint)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 180.0, 10.0, 25.0)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 180.0, 10.0, 25.0)
        inspect(h, 200.0, 12.0, 30.0)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 180.0, 10.0, 25.0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `mixed batch snapshot splits all buckets`() {
        val h = host()
        inspect(h, 180.0, 10.0, 25.0)
        inspect(h, 400.0, 10.0, 25.0)
        inspect(h, Double.NaN, 10.0, 25.0)
        inspect(h, 0.0, 10.0, 25.0)
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["degradedCount"])
        assertEquals(1, snap["failedCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["zeroShaftCount"])
        assertEquals(1, snap["outOfRangeCount"])
        assertEquals(1, snap["invalidCount"])
    }

    @Test
    fun `reset retains degraded counters and clears hint`() {
        val h = host()
        inspect(h, 400.0, 10.0, 25.0)
        h.dispatch(FormEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.outOfRangeCount)
        assertEquals(0, h.reasonCode)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `negative tip fails with negative code`() {
        val h = host()
        inspect(h, 180.0, 10.0, -1.0)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(3, h.state.reasonCode)
    }
}
