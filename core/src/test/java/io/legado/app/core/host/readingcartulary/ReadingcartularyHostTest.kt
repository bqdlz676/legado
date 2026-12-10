package io.legado.app.core.host.readingcartulary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读档案室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcartularyHostTest {

    @Test
    fun `fresh host starts empty with zero retrieval and no disorder`() {
        val h = ReadingcartularyHost()
        assertEquals(ReadingcartularyStage.Empty, h.stage)
        assertEquals(0f, h.state.retrieval, 1e-4f)
        assertFalse(h.state.disordered)
    }

    @Test
    fun `set charters seeds condition and lands ready`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1000))
        assertEquals(ReadingcartularyStage.Ready, h.stage)
        assertEquals(1000, h.state.spec.charterCount)
    }

    @Test
    fun `standard charters and depth compute retrieval`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1000))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(3))
        // 1000/5000×0.4 + 3/6×0.6 = 0.08 + 0.3 = 0.38，不判失序。
        assertEquals(0.38f, h.state.retrieval, 1e-4f)
        assertFalse(h.state.disordered)
        assertEquals(ReadingcartularyStage.Ready, h.stage)
    }

    @Test
    fun `charters below ten clamps to ten and above five thousand clamps to five thousand`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(5))
        assertEquals(10, h.state.spec.charterCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingcartularyEvent.SetCharters(9000))
        assertEquals(5000, h.state.spec.charterCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `depth below one clamps to one and above six clamps to six`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1000))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(0))
        assertEquals(1, h.state.spec.indexDepth)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(9))
        assertEquals(6, h.state.spec.indexDepth)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `shallow depth with many charters marks disordered and degrades`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1500))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(1))
        assertTrue(h.state.disordered)
        assertEquals(1, h.stats.disorderedCount)
        assertEquals(ReadingcartularyMark.DISORDERED, h.lastMark)
        assertEquals(ReadingcartularyStage.Degraded, h.stage)
    }

    @Test
    fun `depth one with exactly one thousand charters does not disorder`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1000))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(1))
        assertFalse(h.state.disordered)
        assertEquals(ReadingcartularyMark.PLAIN, h.lastMark)
    }

    @Test
    fun `deeper depth with many charters does not disorder`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1500))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(2))
        assertFalse(h.state.disordered)
    }

    @Test
    fun `max charters and depth yield full retrieval`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(5000))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(6))
        assertEquals(1f, h.state.retrieval, 1e-4f)
        assertFalse(h.state.disordered)
    }

    @Test
    fun `repeating same charters and depth is idempotent`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1000))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(3))
        h.dispatch(ReadingcartularyEvent.SetCharters(1000))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcartularyMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.38f, h.state.retrieval, 1e-4f)
    }

    @Test
    fun `set depth before charters is rejected and stays empty`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(3))
        assertEquals(ReadingcartularyStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcartularyMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1000))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(3))
        h.dispatch(ReadingcartularyEvent.Reset)
        assertEquals(ReadingcartularyStage.Empty, h.stage)
        assertEquals(0f, h.state.retrieval, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(5))
        h.dispatch(ReadingcartularyEvent.SetCharters(5))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingcartularyStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1000))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(3))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(3))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `disordered not re-counted when charters re-dispatched while still disordered`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1500))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(1))
        h.dispatch(ReadingcartularyEvent.SetCharters(1800))
        assertTrue(h.state.disordered)
        assertEquals(1, h.stats.disorderedCount)
    }

    @Test
    fun `disordered clears when depth deepens`() {
        val h = ReadingcartularyHost()
        h.dispatch(ReadingcartularyEvent.SetCharters(1500))
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(1))
        assertTrue(h.state.disordered)
        h.dispatch(ReadingcartularyEvent.SetIndexDepth(2))
        assertFalse(h.state.disordered)
        assertEquals(1, h.stats.disorderedCount)
        assertEquals(ReadingcartularyStage.Degraded, h.stage)
    }
}
