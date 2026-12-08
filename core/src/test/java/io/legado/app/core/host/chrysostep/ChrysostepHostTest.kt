package io.legado.app.core.host.chrysostep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菊瓣分层排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChrysostepHostTest {

    private fun host() = ChrysostepHost()

    private fun inspect(h: ChrysostepHost, rings: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(RingEvent.Inspect(ringCount = rings, ringDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(RingReason.READY, h.state.reason)
        assertEquals(RingStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `single ring resolves ready`() {
        val h = host()
        inspect(h, 1, 40)
        assertTrue(h.state.resolved)
        assertEquals(listOf(8), h.state.perRingPetals)
        assertEquals(8, h.state.totalPetals)
        assertFalse(h.state.capRings)
        assertEquals(RingReason.READY, h.state.reason)
        assertEquals("chrysostep-ready", h.state.messageKey)
        assertEquals("chrysostep-advice-none", h.state.adviceKey)
        assertEquals(RingMark.READY, h.lastMark)
        assertEquals(RingStage.Ready, h.stage)
    }

    @Test
    fun `two rings grow outward`() {
        val h = host()
        inspect(h, 2, 50)
        assertEquals(listOf(8, 10), h.state.perRingPetals)
        assertEquals(18, h.state.totalPetals)
        assertFalse(h.state.capRings)
        assertEquals(RingStage.Ready, h.stage)
    }

    @Test
    fun `three rings sum to thirty`() {
        val h = host()
        inspect(h, 3, 60)
        assertEquals(listOf(8, 10, 12), h.state.perRingPetals)
        assertEquals(30, h.state.totalPetals)
        assertFalse(h.state.capRings)
        assertEquals(RingStage.Ready, h.stage)
    }

    @Test
    fun `four rings is ready boundary`() {
        val h = host()
        inspect(h, 4, 70)
        assertEquals(listOf(8, 10, 12, 14), h.state.perRingPetals)
        assertEquals(44, h.state.totalPetals)
        assertFalse(h.state.capRings)
        assertEquals(RingStage.Ready, h.stage)
    }

    @Test
    fun `five rings exceed cap and degrade`() {
        val h = host()
        inspect(h, 5, 80)
        assertEquals(listOf(8, 10, 12, 14, 16), h.state.perRingPetals)
        assertEquals(60, h.state.totalPetals)
        assertTrue(h.state.capRings)
        assertEquals(RingReason.RING_TOO_MANY, h.state.reason)
        assertEquals("chrysostep-ring-too-many", h.state.messageKey)
        assertEquals("chrysostep-advice-cap-ring", h.state.adviceKey)
        assertEquals(RingMark.RING_TOO_MANY, h.lastMark)
        assertEquals(RingStage.Degraded, h.stage)
    }

    @Test
    fun `zero ring reports empty key`() {
        val h = host()
        inspect(h, 0, 60)
        assertFalse(h.state.resolved)
        assertEquals(RingReason.RING_ZERO, h.state.reason)
        assertEquals("chrysostep-ring-zero", h.state.messageKey)
        assertEquals("chrysostep-advice-set-ring", h.state.adviceKey)
        assertEquals(0, h.state.totalPetals)
        assertTrue(h.state.perRingPetals.isEmpty())
        assertEquals(RingMark.RING_ZERO, h.lastMark)
        assertEquals(RingStage.Empty, h.stage)
    }

    @Test
    fun `zero diameter reports empty key`() {
        val h = host()
        inspect(h, 3, 0)
        assertFalse(h.state.resolved)
        assertEquals(RingReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("chrysostep-diameter-zero", h.state.messageKey)
        assertEquals("chrysostep-advice-set-diameter", h.state.adviceKey)
        assertEquals(0, h.state.totalPetals)
        assertEquals(RingMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(RingStage.Empty, h.stage)
    }

    @Test
    fun `negative ring fails with invalid code`() {
        val h = host()
        inspect(h, -1, 60)
        assertEquals(RingMark.INVALID, h.lastMark)
        assertEquals("chrysostep-invalid-input", h.lastHint)
        assertEquals(RingStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 3, -1)
        assertEquals(RingStage.Failed, h.stage)
        assertEquals(RingMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 2, 50)
        h.dispatch(RingEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(RingStage.Empty, h.stage)
        assertEquals(RingMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 2, 50)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["capCount"])
    }

    @Test
    fun `cap and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 5, 80)
        inspect(h, 0, 60)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.capCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 2, 50)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(2, h.state.ringCount)
        assertEquals(RingStage.Failed, h.stage)
    }

    @Test
    fun `outer ring carries more petals than inner`() {
        val h = host()
        inspect(h, 4, 70)
        val inner = h.state.perRingPetals.first()
        val outer = h.state.perRingPetals.last()
        assertTrue(outer > inner)
        assertEquals(14, outer)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 2, 50)
        inspect(h, 5, 80)
        h.dispatch(RingEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
