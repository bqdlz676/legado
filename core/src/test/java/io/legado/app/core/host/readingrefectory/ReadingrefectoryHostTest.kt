package io.legado.app.core.host.readingrefectory

import io.legado.app.core.host.readingrefectory.ReadingrefectoryEvent
import io.legado.app.core.host.readingrefectory.ReadingrefectoryHost
import io.legado.app.core.host.readingrefectory.ReadingrefectoryMark
import io.legado.app.core.host.readingrefectory.ReadingrefectoryStage
import io.legado.app.core.host.readingrefectory.ReadingrefectoryStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读膳堂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingrefectoryHostTest {

    @Test
    fun `fresh host is empty with zero endurance`() {
        val h = ReadingrefectoryHost()
        assertEquals(ReadingrefectoryStage.Empty, h.stage)
        assertEquals(0f, h.state.endurance, 1e-6f)
        assertFalse(h.state.pressed)
    }

    @Test
    fun `set seats lands ready with stored count`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        assertEquals(ReadingrefectoryStage.Ready, h.stage)
        assertEquals(30, h.state.spec.seatCount)
    }

    @Test
    fun `turnover before seats is rejected`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetTurnover(4))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingrefectoryMark.REJECTED, h.lastMark)
        assertEquals(ReadingrefectoryStage.Empty, h.stage)
    }

    @Test
    fun `seats below lower bound clamps to four`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(1))
        assertEquals(4, h.state.spec.seatCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingrefectoryMark.CLAMPED, h.lastMark)
        assertEquals(ReadingrefectoryStage.Degraded, h.stage)
    }

    @Test
    fun `seats above upper bound clamps to sixty`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(90))
        assertEquals(60, h.state.spec.seatCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `turnover below lower bound clamps to one`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(0))
        assertEquals(1, h.state.spec.tableTurnover)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingrefectoryMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `turnover above upper bound clamps to eight`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(12))
        assertEquals(8, h.state.spec.tableTurnover)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `turnover at seven flags pressed`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(7))
        assertTrue(h.state.pressed)
        assertEquals(1, h.stats.pressedCount)
        assertEquals(ReadingrefectoryMark.PRESSED, h.lastMark)
        assertEquals(ReadingrefectoryStage.Degraded, h.stage)
    }

    @Test
    fun `turnover six does not press`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(6))
        assertFalse(h.state.pressed)
        assertEquals(0, h.stats.pressedCount)
        assertEquals(ReadingrefectoryStage.Ready, h.stage)
    }

    @Test
    fun `endurance formula matches manual value`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(4))
        assertEquals(0.5285714f, h.state.endurance, 1e-6f)
    }

    @Test
    fun `endurance saturates at one`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(60))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(1))
        assertEquals(1f, h.state.endurance, 1e-6f)
    }

    @Test
    fun `same seats and turnover repeated is idempotent`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(4))
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingrefectoryMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `rejected turnover can be resent after seats ready`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetTurnover(4))
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(4))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingrefectoryStage.Ready, h.stage)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(4))
        h.dispatch(ReadingrefectoryEvent.Reset)
        assertEquals(ReadingrefectoryStage.Empty, h.stage)
        assertEquals(4, h.state.spec.seatCount)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ReadingrefectoryStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `seats event does not double count pressed`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(7))
        h.dispatch(ReadingrefectoryEvent.SetSeats(35))
        assertTrue(h.state.pressed)
        assertEquals(1, h.stats.pressedCount)
    }

    // 主路径：设座数 + 设翻台两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        h.dispatch(ReadingrefectoryEvent.SetTurnover(4))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位座 30、翻台未设取 1，续航 = 30/60×0.6 + (8−1)/7×0.4 = 0.3 + 0.4 = 0.7；翻台未设前不判紧。
    @Test
    fun `seats only blends minimum turnover part`() {
        val h = ReadingrefectoryHost()
        h.dispatch(ReadingrefectoryEvent.SetSeats(30))
        assertEquals(0.7f, h.state.endurance, 1e-4f)
        assertFalse(h.state.pressed)
    }
}
