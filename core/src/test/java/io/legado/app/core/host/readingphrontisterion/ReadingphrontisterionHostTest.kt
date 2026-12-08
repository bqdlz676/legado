package io.legado.app.core.host.readingphrontisterion

import io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionEvent
import io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionHost
import io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionMark
import io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionStage
import io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 思辨室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingphrontisterionHostTest {

    @Test
    fun `fresh host starts empty with zero focus and no drowsy`() {
        val h = ReadingphrontisterionHost()
        assertEquals(ReadingphrontisterionStage.Empty, h.stage)
        assertEquals(0f, h.state.focus, 1e-4f)
        assertFalse(h.state.drowsy)
    }

    @Test
    fun `set seats seeds condition and leaves host non empty`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        assertTrue(h.stage != ReadingphrontisterionStage.Empty)
        assertEquals(20, h.state.spec.seats)
    }

    @Test
    fun `one seat and eight hours land ready without drowsy`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(1))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(8))
        // (40-1)/39×0.4 + 8/10×0.6 = 0.4 + 0.48 = 0.88，时段 8 小时不昏沉。
        assertEquals(0.88f, h.state.focus, 1e-4f)
        assertFalse(h.state.drowsy)
        assertEquals(ReadingphrontisterionStage.Ready, h.stage)
    }

    @Test
    fun `focus blends seat and hour parts at ceiling`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(1))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(10))
        // (40-1)/39×0.4 + 10/10×0.6 = 0.4 + 0.6 = 1.0；时段 10 > 8 仍判昏沉。
        assertEquals(1f, h.state.focus, 1e-4f)
        assertTrue(h.state.drowsy)
    }

    @Test
    fun `empty room and zero hours land at floor`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(40))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(0))
        assertEquals(0f, h.state.focus, 1e-4f)
    }

    @Test
    fun `seats below one clamps to one and counts clamped`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(0))
        assertEquals(1, h.state.spec.seats)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingphrontisterionMark.CLAMPED, h.lastMark)
        assertEquals(ReadingphrontisterionStage.Degraded, h.stage)
    }

    @Test
    fun `seats above forty clamps to forty`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(41))
        assertEquals(40, h.state.spec.seats)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `hours below zero clamps to zero`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(-1))
        assertEquals(0, h.state.spec.quietHours)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `hours above ten clamps to ten`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(11))
        assertEquals(10, h.state.spec.quietHours)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `hours over eight are flagged drowsy`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(9))
        assertTrue(h.state.drowsy)
        assertEquals(1, h.stats.drowsyCount)
        assertEquals(ReadingphrontisterionMark.DROWSY, h.lastMark)
        assertEquals(ReadingphrontisterionStage.Degraded, h.stage)
    }

    @Test
    fun `seats reseat after drowsy does not double count drowsy`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(9))
        assertEquals(1, h.stats.drowsyCount)
        // 坐席重设：昏沉持续，计数不再增加。
        h.dispatch(ReadingphrontisterionEvent.SetSeats(18))
        assertEquals(1, h.stats.drowsyCount)
        assertTrue(h.state.drowsy)
    }

    @Test
    fun `hours exactly eight do not drowse`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(8))
        assertFalse(h.state.drowsy)
        assertEquals(0, h.stats.drowsyCount)
    }

    @Test
    fun `repeating same seats and hours is idempotent`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(5))
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(5))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingphrontisterionMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5051f, h.state.focus, 1e-3f)
    }

    @Test
    fun `quiet before seats is rejected and stays empty`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(5))
        assertEquals(ReadingphrontisterionStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingphrontisterionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(5))
        h.dispatch(ReadingphrontisterionEvent.Reset)
        assertEquals(ReadingphrontisterionStage.Empty, h.stage)
        assertEquals(0f, h.state.focus, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(41))
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        assertEquals(ReadingphrontisterionStage.Degraded, h.stage)
    }

    @Test
    fun `clamped high hours still drowse when over gate`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        // 上限钳制与昏沉闸门相互独立：钳到 10 小时仍 > 8，判昏沉。
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(11))
        assertEquals(10, h.state.spec.quietHours)
        assertTrue(h.state.drowsy)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `mid focus blends seat shortage with quiet hours`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(5))
        // (40-20)/39×0.4 + 5/10×0.6 ≈ 0.2051 + 0.3 = 0.5051。
        assertEquals(0.5051f, h.state.focus, 1e-3f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(41))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(5))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(5))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingphrontisterionStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设坐席 + 设时段两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(20))
        h.dispatch(ReadingphrontisterionEvent.SetQuiet(5))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设坐席下限 1、时段未设取 0，专注 = (40-1)/39×0.4 + 0/10×0.6 = 0.4，时段未超 8 不昏沉。
    @Test
    fun `seats only blends zero hour part`() {
        val h = ReadingphrontisterionHost()
        h.dispatch(ReadingphrontisterionEvent.SetSeats(1))
        assertEquals(0.4f, h.state.focus, 1e-4f)
        assertFalse(h.state.drowsy)
    }
}
