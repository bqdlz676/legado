package io.legado.app.core.host.gardeniastep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 栀子纹圈层排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GardeniastepHostTest {

    private fun host() = GardeniastepHost()

    private fun inspect(h: GardeniastepHost, diameter: Int, rings: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(ringDiameter = diameter, ringCount = rings, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `two rings resolve ready`() {
        val h = host()
        inspect(h, 80, 2)
        assertTrue(h.state.resolved)
        assertEquals(80, h.state.ringDiameter)
        assertEquals(2, h.state.ringCount)
        assertEquals(4, h.state.petalsPerRing)
        assertEquals(8, h.state.totalPetals)
        assertFalse(h.state.needCap)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("gardeniastep-ready", h.state.messageKey)
        assertEquals("gardeniastep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `two rings is cap boundary and not capped`() {
        val h = host()
        inspect(h, 60, 2)
        assertEquals(3, h.state.petalsPerRing)
        assertEquals(6, h.state.totalPetals)
        assertFalse(h.state.needCap)
        assertEquals(2, h.state.advisedRings)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `three rings exceeds cap and advises two`() {
        val h = host()
        inspect(h, 80, 3)
        assertEquals(4, h.state.petalsPerRing)
        assertEquals(12, h.state.totalPetals)
        assertTrue(h.state.needCap)
        assertEquals(StepReason.TOO_MANY_RINGS, h.state.reason)
        assertEquals("gardeniastep-too-many-rings", h.state.messageKey)
        assertEquals("gardeniastep-advice-cap-rings", h.state.adviceKey)
        assertEquals(StepMark.TOO_MANY_RINGS, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(2, h.state.advisedRings)
    }

    @Test
    fun `ring count zero reports empty key`() {
        val h = host()
        inspect(h, 80, 0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals("gardeniastep-count-zero", h.state.messageKey)
        assertEquals("gardeniastep-advice-set-count", h.state.adviceKey)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `ring diameter zero reports empty key`() {
        val h = host()
        inspect(h, 0, 2)
        assertEquals(StepReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("gardeniastep-diameter-zero", h.state.messageKey)
        assertEquals("gardeniastep-advice-set-diameter", h.state.adviceKey)
        assertEquals(StepMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.state.petalsPerRing)
        assertEquals(0, h.state.totalPetals)
        assertEquals(2, h.state.ringCount)
    }

    @Test
    fun `negative ring count fails`() {
        val h = host()
        inspect(h, 80, -1)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("gardeniastep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, -3, 2)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `petals per ring truncates to quotient`() {
        val h = host()
        inspect(h, 85, 2)
        assertEquals(4, h.state.petalsPerRing)
        assertEquals(8, h.state.totalPetals)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `total petals multiplies per ring by rings`() {
        val h = host()
        inspect(h, 100, 2)
        assertEquals(5, h.state.petalsPerRing)
        assertEquals(10, h.state.totalPetals)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `count zero takes precedence over diameter zero`() {
        val h = host()
        inspect(h, 0, 0)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 80, 2)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 80, 2)
        inspect(h, 100, 1)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `cap count accumulates`() {
        val h = host()
        inspect(h, 80, 3)
        inspect(h, 80, 4)
        assertEquals(2, h.stats.capCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `zero diameter preserves ring count in resolution`() {
        val h = host()
        inspect(h, 0, 5)
        assertEquals(0, h.state.ringDiameter)
        assertEquals(5, h.state.ringCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 80, 2)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["capCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["diameterZeroCount"])
    }

    @Test
    fun `综合批次就绪限圈零值非法各分项计数回查`() {
        val h = host()
        inspect(h, 80, 2)
        inspect(h, 100, 1)
        inspect(h, 80, 3)
        inspect(h, 80, 0)
        inspect(h, 0, 2)
        inspect(h, -1, 2)
        val s = h.stats
        assertEquals(6, s.eventTotal)
        assertEquals(2, s.readyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(2, s.emptyCount)
        assertEquals(1, s.countZeroCount)
        assertEquals(1, s.diameterZeroCount)
        assertEquals(1, s.capCount)
        assertEquals(1, s.invalidCount)
    }

    @Test
    fun `空态后再入合法恢复就绪复位保留统计`() {
        val h = host()
        inspect(h, 80, 0)
        inspect(h, 80, 2)
        assertEquals(StepStage.Ready, h.stage)
        assertTrue(h.state.resolved)

        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(StepStage.Empty, h.stage)
    }
}
