package io.legado.app.core.host.readingcollegium2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * 共读院状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcollegiumHostTest {

    private fun fresh() = ReadingcollegiumHost(CollegiumSpec(seatCount = 4, quietLevel = 0.6f))

    @Test
    fun `fresh host starts empty with zero occupied`() {
        val h = fresh()
        assertEquals(CollegiumStage.Empty, h.stage)
        assertEquals(0, h.state.occupied)
        assertEquals(0.6f, h.state.hush, 1e-4f)
    }

    @Test
    fun `seat count below one clamps to one`() {
        val h = ReadingcollegiumHost(CollegiumSpec(seatCount = 0, quietLevel = 0.5f))
        assertEquals(1, h.state.spec.seatCount)
    }

    @Test
    fun `seat count above sixty clamps to sixty`() {
        val h = ReadingcollegiumHost(CollegiumSpec(seatCount = 99, quietLevel = 0.5f))
        assertEquals(60, h.state.spec.seatCount)
    }

    @Test
    fun `quiet below zero clamps to zero`() {
        val h = fresh()
        h.dispatch(ReadingcollegiumEvent.SetQuiet(-0.25f))
        assertEquals(0f, h.state.hush, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `quiet above one clamps to one`() {
        val h = fresh()
        h.dispatch(ReadingcollegiumEvent.SetQuiet(1.4f))
        assertEquals(1f, h.state.hush, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `enter increments and leave decrements occupied`() {
        val h = fresh()
        h.dispatch(ReadingcollegiumEvent.Enter)
        assertEquals(1, h.state.occupied)
        assertEquals(CollegiumStage.Gathering, h.stage)
        h.dispatch(ReadingcollegiumEvent.Leave)
        assertEquals(0, h.state.occupied)
        assertEquals(CollegiumStage.Empty, h.stage)
    }

    @Test
    fun `enter is capped at seat count`() {
        val h = fresh()
        repeat(4) { h.dispatch(ReadingcollegiumEvent.Enter) }
        assertEquals(4, h.state.occupied)
        h.dispatch(ReadingcollegiumEvent.Enter)
        assertEquals(4, h.state.occupied)
    }

    @Test
    fun `leave is floored at zero`() {
        val h = fresh()
        h.dispatch(ReadingcollegiumEvent.Leave)
        assertEquals(0, h.state.occupied)
        h.dispatch(ReadingcollegiumEvent.Leave)
        assertEquals(0, h.state.occupied)
    }

    @Test
    fun `reaching seat count lands full`() {
        val h = fresh()
        repeat(4) { h.dispatch(ReadingcollegiumEvent.Enter) }
        assertEquals(CollegiumStage.Full, h.stage)
        assertEquals(CollegiumMark.FULL, h.lastMark)
        assertEquals(1, h.stats.fullCount)
    }

    @Test
    fun `full enter and empty leave are idempotent`() {
        val h = fresh()
        repeat(4) { h.dispatch(ReadingcollegiumEvent.Enter) }
        h.dispatch(ReadingcollegiumEvent.Enter)
        assertEquals(1, h.stats.idempotentCount)
        val h2 = fresh()
        h2.dispatch(ReadingcollegiumEvent.Leave)
        h2.dispatch(ReadingcollegiumEvent.Leave)
        // 空馆再离不变：第一次离座即被挡回，第二次仍幂等。
        assertEquals(2, h2.stats.idempotentCount)
        assertEquals(0, h2.state.occupied)
    }

    @Test
    fun `repeating same quiet is idempotent`() {
        val h = fresh()
        h.dispatch(ReadingcollegiumEvent.SetQuiet(0.3f))
        h.dispatch(ReadingcollegiumEvent.SetQuiet(0.3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CollegiumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `stage path covers empty gathering full closed`() {
        val h = fresh()
        assertEquals(CollegiumStage.Empty, h.stage)
        h.dispatch(ReadingcollegiumEvent.Enter)
        assertEquals(CollegiumStage.Gathering, h.stage)
        repeat(3) { h.dispatch(ReadingcollegiumEvent.Enter) }
        assertEquals(CollegiumStage.Full, h.stage)
        h.dispatch(ReadingcollegiumEvent.Reset)
        assertEquals(CollegiumStage.Closed, h.stage)
    }

    @Test
    fun `non finite quiet is invalid and leaves state unchanged`() {
        val h = fresh()
        val before = h.state.hush
        h.dispatch(ReadingcollegiumEvent.SetQuiet(Float.NaN))
        assertEquals(CollegiumMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.hush, 1e-4f)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(ReadingcollegiumEvent.Enter)
        h.dispatch(ReadingcollegiumEvent.SetQuiet(0.2f))
        h.dispatch(ReadingcollegiumEvent.Reset)
        assertEquals(0, h.state.occupied)
        assertEquals(0.6f, h.state.hush, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot maps counters and empty baseline all zero`() {
        val h = fresh()
        h.dispatch(ReadingcollegiumEvent.SetQuiet(-0.2f))
        h.dispatch(ReadingcollegiumEvent.SetQuiet(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        assertTrue(ReadingcollegiumStats.Empty.snapshot().values.all { it == 0 })
        val merged = ReadingcollegiumStats.Empty.merge(h.stats)
        assertEquals(h.stats.eventTotal, merged.eventTotal)
    }

    // 主路径：两次入座各计一次成功，successCount=2，occupied=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = fresh()
        h.dispatch(ReadingcollegiumEvent.Enter)
        h.dispatch(ReadingcollegiumEvent.Enter)
        assertEquals(2, h.stats.successCount)
        assertEquals(2, h.state.occupied)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = fresh()
        h.dispatch(ReadingcollegiumEvent.Enter)
        h.dispatch(ReadingcollegiumEvent.Leave)
        h.dispatch(ReadingcollegiumEvent.SetQuiet(0.3f))
        assertEquals(3, h.stats.eventTotal)
    }
}
