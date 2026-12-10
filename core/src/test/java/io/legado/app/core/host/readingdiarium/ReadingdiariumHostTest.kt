package io.legado.app.core.host.readingdiarium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 日志房状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingdiariumHostTest {

    @Test
    fun `fresh host starts empty with zero continuity and no gapped`() {
        val h = ReadingdiariumHost()
        assertEquals(ReadingdiariumStage.Empty, h.stage)
        assertEquals(0f, h.state.continuity, 1e-4f)
        assertFalse(h.state.gapped)
    }

    @Test
    fun `set journals seeds condition and lands ready`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(100))
        assertEquals(ReadingdiariumStage.Ready, h.stage)
        assertEquals(100, h.state.spec.journalCount)
    }

    @Test
    fun `standard journals and span compute half continuity without gapped`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(100))
        h.dispatch(ReadingdiariumEvent.SetSpan(50))
        // 100/200×0.6 + (100−50)/100×0.4 = 0.3 + 0.2 = 0.5；100 < 50×2 不成立，不断档。
        assertEquals(0.5f, h.state.continuity, 1e-4f)
        assertFalse(h.state.gapped)
        assertEquals(ReadingdiariumStage.Ready, h.stage)
    }

    @Test
    fun `journals below one clamps to one and above two hundred clamps to two hundred`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(0))
        assertEquals(1, h.state.spec.journalCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingdiariumEvent.SetJournals(300))
        assertEquals(200, h.state.spec.journalCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `span below one clamps to one and above one hundred clamps to one hundred`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(100))
        h.dispatch(ReadingdiariumEvent.SetSpan(0))
        assertEquals(1, h.state.spec.yearSpan)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingdiariumEvent.SetSpan(150))
        assertEquals(100, h.state.spec.yearSpan)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `sparse journals mark gapped and degrades`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(10))
        h.dispatch(ReadingdiariumEvent.SetSpan(10))
        // 10 < 10×2 = 20，判断档。
        assertTrue(h.state.gapped)
        assertEquals(1, h.stats.gappedCount)
        assertEquals(ReadingdiariumMark.GAPPED, h.lastMark)
        assertEquals(ReadingdiariumStage.Degraded, h.stage)
    }

    @Test
    fun `journals exactly twice span does not gap`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(20))
        h.dispatch(ReadingdiariumEvent.SetSpan(10))
        // 严格小于跨度两倍才断档，20 == 20 临界值不断档。
        assertFalse(h.state.gapped)
    }

    @Test
    fun `journals event reads back gapped without double counting`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(10))
        h.dispatch(ReadingdiariumEvent.SetSpan(10))
        h.dispatch(ReadingdiariumEvent.SetJournals(12))
        assertTrue(h.state.gapped)
        assertEquals(1, h.stats.gappedCount)
        assertEquals(ReadingdiariumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `continuity never exceeds one even at full journals and short span`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(200))
        h.dispatch(ReadingdiariumEvent.SetSpan(1))
        assertTrue(h.state.continuity <= 1f)
        assertTrue(h.state.continuity > 0.99f)
    }

    @Test
    fun `repeating same journals and span is idempotent`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(100))
        h.dispatch(ReadingdiariumEvent.SetSpan(50))
        h.dispatch(ReadingdiariumEvent.SetJournals(100))
        h.dispatch(ReadingdiariumEvent.SetSpan(50))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingdiariumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.continuity, 1e-4f)
    }

    @Test
    fun `set span before journals is rejected and stays empty`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetSpan(50))
        assertEquals(ReadingdiariumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingdiariumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `raising journals clears gapped flag but keeps degraded sticky`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(10))
        h.dispatch(ReadingdiariumEvent.SetSpan(10))
        h.dispatch(ReadingdiariumEvent.SetJournals(50))
        assertFalse(h.state.gapped)
        assertEquals(ReadingdiariumStage.Degraded, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(100))
        h.dispatch(ReadingdiariumEvent.SetSpan(50))
        h.dispatch(ReadingdiariumEvent.Reset)
        assertEquals(ReadingdiariumStage.Empty, h.stage)
        assertEquals(0f, h.state.continuity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(0))
        h.dispatch(ReadingdiariumEvent.SetJournals(100))
        assertEquals(ReadingdiariumStage.Degraded, h.stage)
        assertEquals(100, h.state.spec.journalCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(100))
        h.dispatch(ReadingdiariumEvent.SetSpan(50))
        h.dispatch(ReadingdiariumEvent.SetJournals(100))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingdiariumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(100))
        h.dispatch(ReadingdiariumEvent.SetSpan(50))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设册数 200、跨度未设取 0，脉络 = 200/200×0.6 + (100−0)/100×0.4 = 1.0，不断档。
    @Test
    fun `journals only blends zero span part`() {
        val h = ReadingdiariumHost()
        h.dispatch(ReadingdiariumEvent.SetJournals(200))
        assertEquals(1f, h.state.continuity, 1e-4f)
        assertFalse(h.state.gapped)
    }
}
