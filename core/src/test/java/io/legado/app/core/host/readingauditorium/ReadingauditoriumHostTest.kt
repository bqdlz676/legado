package io.legado.app.core.host.readingauditorium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 听读堂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingauditoriumHostTest {

    @Test
    fun `fresh host starts empty with zero clarity and no reverberant`() {
        val h = ReadingauditoriumHost()
        assertEquals(ReadingauditoriumStage.Empty, h.stage)
        assertEquals(0f, h.state.clarity, 1e-4f)
        assertFalse(h.state.reverberant)
    }

    @Test
    fun `set rows seeds condition and lands ready`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        assertEquals(ReadingauditoriumStage.Ready, h.stage)
        assertEquals(20, h.state.spec.seatRows)
        assertFalse(h.state.reverberant)
    }

    @Test
    fun `standard rows and sources compute middle clarity without reverberant`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(4))
        // (40-20)/39×0.5 + 4/8×0.5 ≈ 0.25641 + 0.25 = 0.50641，不混响。
        assertEquals(0.50641f, h.state.clarity, 1e-4f)
        assertFalse(h.state.reverberant)
        assertEquals(ReadingauditoriumStage.Ready, h.stage)
    }

    @Test
    fun `rows below one clamps to one and counts clamped`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(0))
        assertEquals(1, h.state.spec.seatRows)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingauditoriumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingauditoriumStage.Degraded, h.stage)
    }

    @Test
    fun `rows above forty clamps to forty`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(50))
        assertEquals(40, h.state.spec.seatRows)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sources below one clamps to one and above eight clamps to eight`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(0))
        assertEquals(1, h.state.spec.sources)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingauditoriumEvent.SetSources(9))
        assertEquals(8, h.state.spec.sources)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `many sources marks reverberant and degrades`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(7))
        assertTrue(h.state.reverberant)
        assertEquals(1, h.stats.reverberantCount)
        assertEquals(ReadingauditoriumMark.REVERBERANT, h.lastMark)
        assertEquals(ReadingauditoriumStage.Degraded, h.stage)
    }

    @Test
    fun `sources exactly five does not reverberant`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(5))
        // 严格大于 5 才判混响，临界值 5 不判。
        assertFalse(h.state.reverberant)
    }

    @Test
    fun `sources six reverberant`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(6))
        assertTrue(h.state.reverberant)
        assertEquals(1, h.stats.reverberantCount)
    }

    @Test
    fun `rows event reads back reverberant without double counting`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(7))
        h.dispatch(ReadingauditoriumEvent.SetRows(10))
        assertTrue(h.state.reverberant)
        assertEquals(1, h.stats.reverberantCount)
        assertEquals(ReadingauditoriumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `clarity never exceeds one even at first row and eight sources`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(1))
        h.dispatch(ReadingauditoriumEvent.SetSources(8))
        assertEquals(1f, h.state.clarity, 1e-4f)
        assertTrue(h.state.clarity <= 1f)
    }

    @Test
    fun `back row and single source gives low clarity`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(40))
        h.dispatch(ReadingauditoriumEvent.SetSources(1))
        assertEquals(0.0625f, h.state.clarity, 1e-4f)
    }

    @Test
    fun `repeating same rows and sources is idempotent`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(4))
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingauditoriumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.50641f, h.state.clarity, 1e-4f)
    }

    @Test
    fun `set sources before rows is rejected and stays empty`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetSources(4))
        assertEquals(ReadingauditoriumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingauditoriumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(4))
        h.dispatch(ReadingauditoriumEvent.Reset)
        assertEquals(ReadingauditoriumStage.Empty, h.stage)
        assertEquals(0f, h.state.clarity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(0))
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        assertEquals(ReadingauditoriumStage.Degraded, h.stage)
        assertEquals(20, h.state.spec.seatRows)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(0))
        h.dispatch(ReadingauditoriumEvent.SetRows(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingauditoriumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `reverberant clears when sources reduced`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(7))
        assertTrue(h.state.reverberant)
        h.dispatch(ReadingauditoriumEvent.SetSources(5))
        assertFalse(h.state.reverberant)
        assertEquals(1, h.stats.reverberantCount)
        assertEquals(0.56891f, h.state.clarity, 1e-4f)
        assertEquals(ReadingauditoriumStage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingauditoriumHost()
        h.dispatch(ReadingauditoriumEvent.SetRows(20))
        h.dispatch(ReadingauditoriumEvent.SetSources(4))
        h.dispatch(ReadingauditoriumEvent.SetSources(4))
        assertEquals(3, h.stats.eventTotal)
    }
}
