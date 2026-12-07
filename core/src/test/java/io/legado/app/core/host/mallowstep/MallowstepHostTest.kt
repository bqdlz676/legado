package io.legado.app.core.host.mallowstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 葵纹花层纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MallowstepHostTest {

    private fun host() = MallowstepHost()

    private fun inspect(h: MallowstepHost, flowers: Int, spacing: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(flowerCount = flowers, leafSpacing = spacing, flowerDiameter = diameter, nowMs = nowMs))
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
    fun `normal spacing resolves ready`() {
        val h = host()
        inspect(h, 4, 40, 8)
        assertTrue(h.state.resolved)
        assertEquals(10, h.state.layerHeight)
        assertEquals(0, h.state.lastRemainder)
        assertFalse(h.state.needReduce)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("mallowstep-ready", h.state.messageKey)
        assertEquals("mallowstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `crowded layer degrades`() {
        val h = host()
        inspect(h, 5, 40, 10)
        assertFalse(h.state.resolved)
        assertEquals(8, h.state.layerHeight)
        assertEquals(0, h.state.lastRemainder)
        assertTrue(h.state.needReduce)
        assertEquals(StepReason.TOO_CROWDED, h.state.reason)
        assertEquals("mallowstep-too-crowded", h.state.messageKey)
        assertEquals("mallowstep-advice-reduce-flowers", h.state.adviceKey)
        assertEquals(StepMark.TOO_CROWDED, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `layer equal diameter is not reduce`() {
        val h = host()
        inspect(h, 4, 40, 10)
        assertEquals(10, h.state.layerHeight)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `remainder recorded after division`() {
        val h = host()
        inspect(h, 6, 50, 8)
        assertEquals(8, h.state.layerHeight)
        assertEquals(2, h.state.lastRemainder)
        assertFalse(h.state.needReduce)
    }

    @Test
    fun `zero spacing reports empty`() {
        val h = host()
        inspect(h, 4, 0, 8)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.NO_SPACE, h.state.reason)
        assertEquals("mallowstep-no-space", h.state.messageKey)
        assertEquals("mallowstep-advice-set-spacing", h.state.adviceKey)
        assertEquals(0, h.state.layerHeight)
        assertEquals(0, h.state.lastRemainder)
        assertEquals(StepMark.NO_SPACE, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `zero flower count fails invalid`() {
        val h = host()
        inspect(h, 0, 40, 8)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("mallowstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative flower count fails`() {
        val h = host()
        inspect(h, -1, 40, 8)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative spacing fails`() {
        val h = host()
        inspect(h, 4, -1, 8)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 4, 40, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero diameter stays ready when layer nonnegative`() {
        val h = host()
        inspect(h, 4, 40, 0)
        assertTrue(h.state.resolved)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 4, 40, 8)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only ready count`() {
        val h = host()
        inspect(h, 4, 40, 8)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["crowdCount"])
    }

    @Test
    fun `crowded and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 5, 40, 10)
        inspect(h, 4, 0, 8)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.crowdCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 4, 40, 8)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.flowerCount)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `layer height and remainder truncate integer division`() {
        val h = host()
        inspect(h, 5, 17, 8)
        assertEquals(3, h.state.layerHeight)
        assertEquals(2, h.state.lastRemainder)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 4, 40, 8)
        inspect(h, 5, 40, 10)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
