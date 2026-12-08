package io.legado.app.core.host.foliohalve

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分折几何单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class HalveHostTest {

    @Test
    fun `fresh host starts empty with zero snapshot`() {
        val h = HalveHost()
        assertEquals(HalveStage.Empty, h.stage)
        assertEquals(0, h.state.fullW)
        assertEquals(0, h.state.folds)
        assertEquals(0, h.state.foldW)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.stillIntegral)
    }

    @Test
    fun `exact division yields zero remainder and integral flag`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(300, 6, 1000L))
        assertEquals(HalveStage.Ready, h.stage)
        assertEquals(300, h.state.fullW)
        assertEquals(6, h.state.folds)
        assertEquals(50, h.state.foldW)
        assertEquals(0, h.state.remainder)
        assertTrue(h.state.stillIntegral)
    }

    @Test
    fun `non exact division keeps remainder and marks non integral`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(100, 3, 1000L))
        assertEquals(33, h.state.foldW)
        assertEquals(1, h.state.remainder)
        assertFalse(h.state.stillIntegral)
    }

    @Test
    fun `suggested folds equals current when width divides evenly`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(300, 6, 1000L))
        assertEquals(6, h.state.suggestedFolds)
    }

    @Test
    fun `suggested folds drops to largest divisor under current count`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(300, 7, 1000L))
        assertEquals(6, h.state.suggestedFolds)
    }

    @Test
    fun `prime width falls back to one suggested fold`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(29, 5, 1000L))
        assertEquals(1, h.state.suggestedFolds)
    }

    @Test
    fun `folds beyond width clamp to width and degrade`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(5, 8, 1000L))
        assertEquals(5, h.state.folds)
        assertEquals(1, h.state.foldW)
        assertEquals(HalveStage.Degraded, h.stage)
        assertEquals(HalveMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `zero width lands empty and counts empty`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(0, 6, 1000L))
        assertEquals(HalveStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(HalveMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero folds lands empty`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(300, 0, 1000L))
        assertEquals(HalveStage.Empty, h.stage)
        assertEquals(0, h.state.foldW)
    }

    @Test
    fun `negative width enters failed`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(-1, 6, 1000L))
        assertEquals(HalveStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
        assertEquals(HalveMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative folds enters failed`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(300, -2, 1000L))
        assertEquals(HalveStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `events after failed are rejected`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(-1, 6, 1000L))
        h.dispatch(HalveEvent.SetSheet(300, 6, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(HalveMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(300, 6, 1000L))
        h.dispatch(HalveEvent.SetSheet(300, 6, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(HalveMark.IDEMPOTENT, h.lastMark)
        assertEquals(50, h.state.foldW)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(300, 6, 1000L))
        h.dispatch(HalveEvent.Reset)
        assertEquals(HalveStage.Empty, h.stage)
        assertEquals(0, h.state.folds)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(HalveMark.RESET, h.lastMark)
    }

    @Test
    fun `empty snapshot keeps suggested folds zero`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(0, 0, 1000L))
        assertEquals(0, h.state.suggestedFolds)
        assertEquals(0, h.state.foldW)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(300, 7, 1000L))
        h.dispatch(HalveEvent.SetSheet(300, 7, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = HalveStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
