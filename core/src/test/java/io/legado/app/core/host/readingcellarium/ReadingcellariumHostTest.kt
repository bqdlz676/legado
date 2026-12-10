package io.legado.app.core.host.readingcellarium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读酒窖藏书状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcellariumHostTest {

    @Test
    fun `fresh host starts empty with zero calm and no musty`() {
        val h = ReadingcellariumHost()
        assertEquals(ReadingcellariumStage.Empty, h.stage)
        assertEquals(0f, h.state.calm, 1e-4f)
        assertFalse(h.state.musty)
    }

    @Test
    fun `set racks seeds condition and lands ready`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        assertEquals(ReadingcellariumStage.Ready, h.stage)
        assertEquals(30, h.state.spec.rackCount)
    }

    @Test
    fun `standard racks and ideal temp compute high calm without musty`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        h.dispatch(ReadingcellariumEvent.SetTemp(12f))
        // 30/60×0.4 + (1 − 0)×0.6 = 0.2 + 0.6 = 0.8，不判霉湿。
        assertEquals(0.8f, h.state.calm, 1e-4f)
        assertFalse(h.state.musty)
        assertEquals(ReadingcellariumStage.Ready, h.stage)
    }

    @Test
    fun `racks below two clamps to two and above sixty clamps to sixty`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(0))
        assertEquals(2, h.state.spec.rackCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingcellariumEvent.SetRacks(70))
        assertEquals(60, h.state.spec.rackCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `temp below two clamps to two and above twenty four clamps to twenty four`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        h.dispatch(ReadingcellariumEvent.SetTemp(-5f))
        assertEquals(2f, h.state.spec.cellarTempC, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingcellariumEvent.SetTemp(30f))
        assertEquals(24f, h.state.spec.cellarTempC, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `warm temp marks musty and degrades`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        h.dispatch(ReadingcellariumEvent.SetTemp(21f))
        assertTrue(h.state.musty)
        assertEquals(1, h.stats.mustyCount)
        assertEquals(ReadingcellariumMark.MUSTY, h.lastMark)
        assertEquals(ReadingcellariumStage.Degraded, h.stage)
    }

    @Test
    fun `temp exactly twenty does not musty`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        h.dispatch(ReadingcellariumEvent.SetTemp(20f))
        assertFalse(h.state.musty)
        assertEquals(ReadingcellariumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max racks and ideal temp yield full calm`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(60))
        h.dispatch(ReadingcellariumEvent.SetTemp(12f))
        assertEquals(1f, h.state.calm, 1e-4f)
        assertFalse(h.state.musty)
    }

    @Test
    fun `repeating same racks and temp is idempotent`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        h.dispatch(ReadingcellariumEvent.SetTemp(12f))
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        h.dispatch(ReadingcellariumEvent.SetTemp(12f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcellariumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.8f, h.state.calm, 1e-4f)
    }

    @Test
    fun `set temp before racks is rejected and stays empty`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetTemp(12f))
        assertEquals(ReadingcellariumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcellariumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite temp enters failed and later events are rejected`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        h.dispatch(ReadingcellariumEvent.SetTemp(Float.POSITIVE_INFINITY))
        assertEquals(ReadingcellariumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingcellariumEvent.SetRacks(20))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcellariumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        h.dispatch(ReadingcellariumEvent.SetTemp(12f))
        h.dispatch(ReadingcellariumEvent.Reset)
        assertEquals(ReadingcellariumStage.Empty, h.stage)
        assertEquals(0f, h.state.calm, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(0))
        h.dispatch(ReadingcellariumEvent.SetRacks(40))
        assertEquals(ReadingcellariumStage.Degraded, h.stage)
        assertTrue(h.state.spec.rackCount == 40)
    }

    @Test
    fun `far from ideal temp lowers calm`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(2))
        h.dispatch(ReadingcellariumEvent.SetTemp(4f))
        // 2/60×0.4 + (1 − |4−12|/24)×0.6 ≈ 0.0133 + 0.4 = 0.4133；4℃ 不判霉湿。
        assertEquals(0.4133f, h.state.calm, 1e-3f)
        assertFalse(h.state.musty)
    }

    @Test
    fun `clamped racks with mild temp does not musty`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(70))
        h.dispatch(ReadingcellariumEvent.SetTemp(12f))
        assertTrue(h.state.spec.rackCount == 60)
        assertFalse(h.state.musty)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(0))
        h.dispatch(ReadingcellariumEvent.SetRacks(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingcellariumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        h.dispatch(ReadingcellariumEvent.SetTemp(12f))
        h.dispatch(ReadingcellariumEvent.SetTemp(12f))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `musty clears when temp cools`() {
        val h = ReadingcellariumHost()
        h.dispatch(ReadingcellariumEvent.SetRacks(30))
        h.dispatch(ReadingcellariumEvent.SetTemp(21f))
        assertTrue(h.state.musty)
        h.dispatch(ReadingcellariumEvent.SetTemp(12f))
        assertFalse(h.state.musty)
        assertEquals(1, h.stats.mustyCount)
        assertEquals(0.8f, h.state.calm, 1e-4f)
        assertEquals(ReadingcellariumStage.Degraded, h.stage)
    }
}
