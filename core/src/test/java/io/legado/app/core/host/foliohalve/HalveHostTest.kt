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

    @Test
    fun `折数恰等于宽不夹紧建议折数回退夹紧后回算`() {
        val equal = HalveHost()
        equal.dispatch(HalveEvent.SetSheet(5, 5, 1L))
        assertEquals(HalveStage.Ready, equal.stage)
        assertEquals(0, equal.stats.clampedCount)
        assertEquals(1, equal.state.foldW)
        assertEquals(5, equal.state.suggestedFolds)

        val divisor = HalveHost()
        divisor.dispatch(HalveEvent.SetSheet(12, 5, 1L))
        assertEquals(4, divisor.state.suggestedFolds)

        val clamped = HalveHost()
        clamped.dispatch(HalveEvent.SetSheet(5, 8, 1L))
        assertEquals(5, clamped.state.folds)
        assertEquals(5, clamped.state.suggestedFolds)
    }

    @Test
    fun `综合批次分桶计数复位保留统计与时刻回带`() {
        val h = HalveHost()
        h.dispatch(HalveEvent.SetSheet(300, 6, 1000L))
        h.dispatch(HalveEvent.SetSheet(100, 3, 1001L))
        h.dispatch(HalveEvent.SetSheet(300, 7, 1002L))
        h.dispatch(HalveEvent.SetSheet(0, 6, 1003L))
        h.dispatch(HalveEvent.SetSheet(5, 8, 1004L))
        h.dispatch(HalveEvent.SetSheet(-1, 6, 1005L))
        h.dispatch(HalveEvent.SetSheet(300, 6, 1006L))
        val s = h.stats
        assertEquals(7, s.eventTotal)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.emptyCount)
        assertEquals(0, s.idempotentCount)
        assertEquals(4, s.successCount)
        assertEquals(1, s.failedCount)
        // SetSheet(-1) fail 进 Failed 态（Host.kt:81-83），其后 reject 不回带（:78-80）；末次合法打点=1004
        assertEquals(1004L, s.lastSeenMs)

        h.dispatch(HalveEvent.Reset)
        assertEquals(7, h.stats.eventTotal)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(HalveStage.Empty, h.stage)
    }
}
