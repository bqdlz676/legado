package io.legado.app.core.host.plumstem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 梅纹压印·枝段转折纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PlumstemHostTest {

    private fun host() = PlumstemHost()

    private fun inspect(h: PlumstemHost, segments: Int, length: Int, angles: List<Int>, nowMs: Long = 0L) {
        h.dispatch(StemEvent.Inspect(segmentCount = segments, branchLength = length, angles = angles, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StemReason.READY, h.state.reason)
        assertEquals(StemStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `measured angles resolve ready`() {
        val h = host()
        inspect(h, 4, 80, listOf(1, 1, 1, 1))
        assertTrue(h.state.resolved)
        assertEquals(20, h.state.segmentLength)
        assertEquals(0, h.state.segmentRemainder)
        assertEquals(4L, h.state.totalAngle)
        assertFalse(h.state.overFold)
        assertEquals(6, h.state.advisedAngle)
        assertEquals(StemReason.READY, h.state.reason)
        assertEquals("plumstem-ready", h.state.messageKey)
        assertEquals("plumstem-advice-none", h.state.adviceKey)
        assertEquals(StemMark.READY, h.lastMark)
        assertEquals(StemStage.Ready, h.stage)
    }

    @Test
    fun `over fold degrades with flatten advice`() {
        val h = host()
        inspect(h, 4, 80, listOf(2, 2, 2, 2))
        assertFalse(h.state.resolved)
        assertEquals(8L, h.state.totalAngle)
        assertTrue(h.state.overFold)
        assertEquals(20, h.state.segmentLength)
        assertEquals(StemReason.OVER_FOLD, h.state.reason)
        assertEquals("plumstem-over-fold", h.state.messageKey)
        assertEquals("plumstem-advice-flatten-angle", h.state.adviceKey)
        assertEquals(StemMark.OVER_FOLD, h.lastMark)
        assertEquals(StemStage.Degraded, h.stage)
    }

    @Test
    fun `angle at boundary six does not over fold`() {
        val h = host()
        inspect(h, 4, 80, listOf(2, 2, 1, 1))
        assertFalse(h.state.overFold)
        assertEquals(6L, h.state.totalAngle)
        assertEquals(StemStage.Ready, h.stage)
    }

    @Test
    fun `angle just over six over folds`() {
        val h = host()
        inspect(h, 4, 80, listOf(2, 2, 2, 1))
        assertTrue(h.state.overFold)
        assertEquals(7L, h.state.totalAngle)
        assertEquals(StemStage.Degraded, h.stage)
    }

    @Test
    fun `segment length division echoes remainder`() {
        val h = host()
        inspect(h, 3, 100, listOf(1))
        assertEquals(33, h.state.segmentLength)
        assertEquals(1, h.state.segmentRemainder)
        assertEquals(1L, h.state.totalAngle)
        assertEquals(StemStage.Ready, h.stage)
    }

    @Test
    fun `zero segment reports empty key`() {
        val h = host()
        inspect(h, 0, 80, emptyList())
        assertFalse(h.state.resolved)
        assertEquals(StemReason.NO_SEGMENT, h.state.reason)
        assertEquals("plumstem-no-segment", h.state.messageKey)
        assertEquals("plumstem-advice-add-segment", h.state.adviceKey)
        assertEquals(0, h.state.segmentLength)
        assertEquals(0, h.state.segmentRemainder)
        assertFalse(h.state.overFold)
        assertEquals(StemMark.NO_SEGMENT, h.lastMark)
        assertEquals(StemStage.Empty, h.stage)
    }

    @Test
    fun `negative segment count fails`() {
        val h = host()
        inspect(h, -1, 80, listOf(1))
        assertEquals(StemMark.INVALID, h.lastMark)
        assertEquals("plumstem-invalid-input", h.lastHint)
        assertEquals(StemStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative branch length fails`() {
        val h = host()
        inspect(h, 4, -1, listOf(1))
        assertEquals(StemStage.Failed, h.stage)
        assertEquals(StemMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative angle fails`() {
        val h = host()
        inspect(h, 4, 80, listOf(1, -1, 1, 1))
        assertEquals(StemStage.Failed, h.stage)
        assertEquals(StemMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 4, 80, listOf(1, 1, 1, 1))
        h.dispatch(StemEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(0L, h.state.totalAngle)
        assertEquals(StemStage.Empty, h.stage)
        assertEquals(StemMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 4, 80, listOf(1, 1, 1, 1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["overFoldCount"])
    }

    @Test
    fun `over fold and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 4, 80, listOf(2, 2, 2, 2))
        inspect(h, 0, 80, emptyList())
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.overFoldCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 4, 80, listOf(1, 1, 1, 1))
        inspect(h, -3, 1, listOf(1))
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.segmentCount)
        assertEquals(80, h.state.branchLength)
        assertEquals(StemStage.Failed, h.stage)
    }

    @Test
    fun `total angle sums into long accumulation`() {
        val h = host()
        inspect(h, 2, 40, listOf(3, 3))
        assertEquals(6L, h.state.totalAngle)
        assertFalse(h.state.overFold)
        assertEquals(20, h.state.segmentLength)
        assertEquals(0, h.state.segmentRemainder)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 4, 80, listOf(1, 1, 1, 1))
        inspect(h, 4, 80, listOf(2, 2, 2, 2))
        h.dispatch(StemEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
