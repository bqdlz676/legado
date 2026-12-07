package io.legado.app.core.host.cassiastep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 木犀纹簇距排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CassiastepHostTest {

    private fun host() = CassiastepHost()

    private fun inspect(h: CassiastepHost, clusters: Int, width: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(clusterCount = clusters, sheetWidth = width, flowerDiameter = diameter, nowMs = nowMs))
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
    fun `four clusters resolve ready with gap eighty`() {
        val h = host()
        inspect(h, 4, 360, 40)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.clusterCount)
        assertEquals(360, h.state.sheetWidth)
        assertEquals(40, h.state.flowerDiameter)
        assertEquals(80, h.state.perGap)
        assertEquals(0, h.state.tailRemain)
        assertFalse(h.state.needReduce)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("cassiastep-ready", h.state.messageKey)
        assertEquals("cassiastep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `ready keeps advised cluster count unchanged`() {
        val h = host()
        inspect(h, 4, 360, 40)
        assertEquals(4, h.state.advisedClusters)
    }

    @Test
    fun `gap equal to diameter is not reduce`() {
        val h = host()
        inspect(h, 8, 360, 40)
        assertEquals(40, h.state.perGap)
        assertEquals(0, h.state.tailRemain)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `gap below diameter flags reduce and backs off`() {
        val h = host()
        inspect(h, 10, 360, 40)
        assertEquals(32, h.state.perGap)
        assertEquals(0, h.state.tailRemain)
        assertTrue(h.state.needReduce)
        assertEquals(StepReason.TOO_MANY, h.state.reason)
        assertEquals("cassiastep-too-many", h.state.messageKey)
        assertEquals("cassiastep-advice-reduce-clusters", h.state.adviceKey)
        assertEquals(StepMark.TOO_MANY, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(4, h.state.advisedClusters)
    }

    @Test
    fun `tail remainder keeps leftover width`() {
        val h = host()
        inspect(h, 4, 321, 40)
        assertEquals(70, h.state.perGap)
        assertEquals(1, h.state.tailRemain)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `cluster zero reports empty key`() {
        val h = host()
        inspect(h, 0, 360, 40)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals("cassiastep-count-zero", h.state.messageKey)
        assertEquals("cassiastep-advice-set-count", h.state.adviceKey)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(4, h.state.advisedClusters)
    }

    @Test
    fun `width zero reports empty key`() {
        val h = host()
        inspect(h, 4, 0, 40)
        assertEquals(StepReason.WIDTH_ZERO, h.state.reason)
        assertEquals("cassiastep-width-zero", h.state.messageKey)
        assertEquals("cassiastep-advice-set-width", h.state.adviceKey)
        assertEquals(StepMark.WIDTH_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.state.perGap)
    }

    @Test
    fun `diameter zero reports empty key`() {
        val h = host()
        inspect(h, 4, 360, 0)
        assertEquals(StepReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("cassiastep-diameter-zero", h.state.messageKey)
        assertEquals("cassiastep-advice-set-diameter", h.state.adviceKey)
        assertEquals(StepMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative cluster fails`() {
        val h = host()
        inspect(h, -1, 360, 40)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("cassiastep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 4, -2, 40)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 4, 360, -3)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `cluster zero takes precedence over width zero`() {
        val h = host()
        inspect(h, 0, 0, 40)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 4, 360, 40)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready and reduce counts accumulate`() {
        val h = host()
        inspect(h, 4, 360, 40)
        inspect(h, 10, 360, 40)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.reduceCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 4, 360, 40)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["reduceCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["widthZeroCount"])
    }
}
