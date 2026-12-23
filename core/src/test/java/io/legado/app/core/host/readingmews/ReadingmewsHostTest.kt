package io.legado.app.core.host.readingmews

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读鹰舍改书库状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingmewsHostTest {

    @Test
    fun `fresh host starts empty with zero capacity and no cramp`() {
        val h = ReadingmewsHost()
        assertEquals(ReadingmewsStage.Empty, h.stage)
        assertEquals(0f, h.state.capacity, 1e-4f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `set stalls seeds condition and lands ready`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(12))
        assertEquals(ReadingmewsStage.Ready, h.stage)
        assertEquals(12, h.state.spec.stallCount)
    }

    @Test
    fun `standard stalls and aisle compute capacity without cramp`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(12))
        h.dispatch(ReadingmewsEvent.SetAisle(1500f))
        // 12/24×0.6 + 1500/2400×0.4 = 0.3 + 0.25 = 0.55，不判逼仄。
        assertEquals(0.55f, h.state.capacity, 1e-4f)
        assertFalse(h.state.cramped)
        assertEquals(ReadingmewsStage.Ready, h.stage)
        assertEquals(ReadingmewsMark.PLAIN, h.lastMark)
    }

    @Test
    fun `stalls below two clamps to two and counts clamped`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(1))
        assertEquals(2, h.state.spec.stallCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingmewsMark.CLAMPED, h.lastMark)
        assertEquals(ReadingmewsStage.Degraded, h.stage)
    }

    @Test
    fun `stalls above twenty four clamps to twenty four`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(30))
        assertEquals(24, h.state.spec.stallCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `narrow aisle clamps to six hundred and wide aisle clamps to two thousand four hundred`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(12))
        h.dispatch(ReadingmewsEvent.SetAisle(300f))
        assertEquals(600f, h.state.spec.aisleWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingmewsEvent.SetAisle(3000f))
        assertEquals(2400f, h.state.spec.aisleWidthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `aisle below eight hundred marks cramped and degrades`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(12))
        h.dispatch(ReadingmewsEvent.SetAisle(700f))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(ReadingmewsMark.CRAMPED, h.lastMark)
        assertEquals(ReadingmewsStage.Degraded, h.stage)
    }

    @Test
    fun `aisle exactly eight hundred does not cramp`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(12))
        h.dispatch(ReadingmewsEvent.SetAisle(800f))
        assertFalse(h.state.cramped)
        assertEquals(ReadingmewsMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max stalls and aisle yield full capacity`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(24))
        h.dispatch(ReadingmewsEvent.SetAisle(2400f))
        assertEquals(1f, h.state.capacity, 1e-4f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `repeating same stalls and aisle is idempotent`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(12))
        h.dispatch(ReadingmewsEvent.SetAisle(1500f))
        h.dispatch(ReadingmewsEvent.SetStalls(12))
        h.dispatch(ReadingmewsEvent.SetAisle(1500f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingmewsMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.55f, h.state.capacity, 1e-4f)
    }

    @Test
    fun `set aisle before stalls is rejected and stays empty`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetAisle(1500f))
        assertEquals(ReadingmewsStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingmewsMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite aisle enters failed and later events are rejected`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(12))
        h.dispatch(ReadingmewsEvent.SetAisle(Float.NEGATIVE_INFINITY))
        assertEquals(ReadingmewsStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingmewsEvent.SetStalls(16))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingmewsMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(12))
        h.dispatch(ReadingmewsEvent.SetAisle(1500f))
        h.dispatch(ReadingmewsEvent.Reset)
        assertEquals(ReadingmewsStage.Empty, h.stage)
        assertEquals(0f, h.state.capacity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(1))
        h.dispatch(ReadingmewsEvent.SetStalls(1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingmewsStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `aisle just under gate stays cramped`() {
        val h = ReadingmewsHost()
        h.dispatch(ReadingmewsEvent.SetStalls(6))
        h.dispatch(ReadingmewsEvent.SetAisle(799f))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(ReadingmewsMark.CRAMPED, h.lastMark)
    }
}
