package io.legado.app.core.host.readingambulacrum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 廊段通行状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingambulacrumHostTest {

    @Test
    fun `fresh host starts empty with zero flow and no congested`() {
        val h = ReadingambulacrumHost()
        assertEquals(ReadingambulacrumStage.Empty, h.stage)
        assertEquals(0f, h.state.flow, 1e-4f)
        assertFalse(h.state.congested)
        assertEquals(1, h.state.spec.bays)
        assertEquals(0, h.state.spec.turnNodes)
    }

    @Test
    fun `set bays seeds condition and lands ready`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(1))
        assertEquals(ReadingambulacrumStage.Ready, h.stage)
        assertEquals(1, h.state.spec.bays)
        // 1/80×0.55 + (16−0)/16×0.45 = 0.006875 + 0.45 = 0.456875
        assertEquals(0.456875f, h.state.flow, 1e-4f)
        assertFalse(h.state.congested)
    }

    @Test
    fun `bays below one clamps to one and above eighty clamps to eighty`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(0))
        assertEquals(1, h.state.spec.bays)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingambulacrumEvent.SetBays(100))
        assertEquals(80, h.state.spec.bays)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingambulacrumStage.Degraded, h.stage)
    }

    @Test
    fun `turns before bays is rejected and stays empty`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetTurns(4))
        assertEquals(ReadingambulacrumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingambulacrumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `turns below zero clamps to zero and above sixteen clamps to sixteen`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(10))
        h.dispatch(ReadingambulacrumEvent.SetTurns(-3))
        assertEquals(0, h.state.spec.turnNodes)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingambulacrumEvent.SetTurns(20))
        assertEquals(16, h.state.spec.turnNodes)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `turns above twelve marks congested and degrades`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(40))
        h.dispatch(ReadingambulacrumEvent.SetTurns(13))
        assertTrue(h.state.congested)
        assertEquals(ReadingambulacrumStage.Degraded, h.stage)
        assertEquals(1, h.stats.congestedCount)
        // 40/80×0.55 + (16−13)/16×0.45 = 0.275 + 0.084375 = 0.359375
        assertEquals(0.359375f, h.state.flow, 1e-4f)
    }

    @Test
    fun `turns exactly twelve is not congested because gate is strict`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(40))
        h.dispatch(ReadingambulacrumEvent.SetTurns(12))
        assertFalse(h.state.congested)
        assertEquals(ReadingambulacrumStage.Ready, h.stage)
        assertEquals(0, h.stats.congestedCount)
    }

    @Test
    fun `repeated same bays is idempotent and counts once`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(20))
        h.dispatch(ReadingambulacrumEvent.SetBays(20))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(ReadingambulacrumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated same turns is idempotent and keeps flow stable`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(20))
        h.dispatch(ReadingambulacrumEvent.SetTurns(6))
        val before = h.state.flow
        h.dispatch(ReadingambulacrumEvent.SetTurns(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(before, h.state.flow, 1e-6f)
    }

    @Test
    fun `clamped raw value repeats are still idempotent on raw compare`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(200))
        h.dispatch(ReadingambulacrumEvent.SetTurns(3))
        h.dispatch(ReadingambulacrumEvent.SetTurns(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(3, h.state.spec.turnNodes)
    }

    @Test
    fun `reset returns to empty and keeps cumulative stats`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(30))
        h.dispatch(ReadingambulacrumEvent.SetTurns(5))
        val events = h.stats.eventTotal
        h.dispatch(ReadingambulacrumEvent.Reset)
        assertEquals(ReadingambulacrumStage.Empty, h.stage)
        assertEquals(1, h.state.spec.bays)
        assertEquals(0, h.state.spec.turnNodes)
        assertEquals(0f, h.state.flow, 1e-4f)
        assertFalse(h.state.congested)
        assertEquals(events + 1, h.stats.eventTotal)
    }

    @Test
    fun `flow stays inside zero one at extreme pairs`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(80))
        h.dispatch(ReadingambulacrumEvent.SetTurns(0))
        // 80/80×0.55 + 16/16×0.45 = 1.0，恰好压在上限
        assertEquals(1f, h.state.flow, 1e-4f)
        h.dispatch(ReadingambulacrumEvent.Reset)
        h.dispatch(ReadingambulacrumEvent.SetBays(1))
        h.dispatch(ReadingambulacrumEvent.SetTurns(16))
        // 1/80×0.55 + 0 = 0.006875，不低于 0
        assertEquals(0.006875f, h.state.flow, 1e-4f)
    }

    @Test
    fun `stats snapshot exposes six stable keys and empty is zero`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(10))
        val snap = h.stats.snapshot()
        assertEquals(setOf("eventTotal", "rejectedCount", "clampedCount", "congestedCount", "idempotentCount", "successCount"), snap.keys)
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val empty = ReadingambulacrumStats.Empty
        assertEquals(0, empty.eventTotal)
        assertEquals(0, empty.congestedCount)
        assertTrue(empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `congested clears when turns reduced`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(40))
        h.dispatch(ReadingambulacrumEvent.SetTurns(13))
        assertTrue(h.state.congested)
        h.dispatch(ReadingambulacrumEvent.SetTurns(6))
        assertFalse(h.state.congested)
        assertEquals(1, h.stats.congestedCount)
        assertEquals(0.55625f, h.state.flow, 1e-4f)
        assertEquals(ReadingambulacrumStage.Degraded, h.stage)
    }

    @Test
    fun `bays event keeps congested mark without double count`() {
        val h = ReadingambulacrumHost()
        h.dispatch(ReadingambulacrumEvent.SetBays(40))
        h.dispatch(ReadingambulacrumEvent.SetTurns(13))
        h.dispatch(ReadingambulacrumEvent.SetBays(50))
        assertTrue(h.state.congested)
        assertEquals(1, h.stats.congestedCount)
        assertEquals(0.428125f, h.state.flow, 1e-4f)
        assertEquals(3, h.stats.eventTotal)
    }
}
