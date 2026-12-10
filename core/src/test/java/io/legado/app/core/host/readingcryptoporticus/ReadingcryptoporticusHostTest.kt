package io.legado.app.core.host.readingcryptoporticus

import io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusEvent
import io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusHost
import io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusMark
import io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusStage
import io.legado.app.core.host.readingcryptoporticus.ReadingcryptoporticusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地下廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcryptoporticusHostTest {

    @Test
    fun `fresh host starts empty with zero coolness and no damp`() {
        val h = ReadingcryptoporticusHost()
        assertEquals(ReadingcryptoporticusStage.Empty, h.stage)
        assertEquals(0f, h.state.coolness, 1e-4f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `set length seeds condition and leaves host non empty`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(100))
        assertTrue(h.stage != ReadingcryptoporticusStage.Empty)
        assertEquals(100, h.state.spec.corridorLengthM)
    }

    @Test
    fun `full corridor and twenty skylights land ready without damp`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(200))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(20))
        // 200/200×0.5 + (20−20)/20×0.5 = 0.5 + 0 = 0.5；天窗 20 不小于 2，不潮湿。
        assertEquals(0.5f, h.state.coolness, 1e-4f)
        assertFalse(h.state.damp)
        assertEquals(ReadingcryptoporticusStage.Ready, h.stage)
    }

    @Test
    fun `coolness blends length and skylight parts`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(100))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(10))
        // 100/200×0.5 + (20−10)/20×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.coolness, 1e-4f)
    }

    @Test
    fun `length below ten clamps to ten and counts clamped`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(4))
        assertEquals(10, h.state.spec.corridorLengthM)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcryptoporticusMark.CLAMPED, h.lastMark)
        assertEquals(ReadingcryptoporticusStage.Degraded, h.stage)
    }

    @Test
    fun `length above two hundred clamps to two hundred`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(260))
        assertEquals(200, h.state.spec.corridorLengthM)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `skylights below zero clamps to zero`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(100))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(-1))
        assertEquals(0, h.state.spec.skylightCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcryptoporticusMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `skylights above twenty clamps to twenty`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(100))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(25))
        assertEquals(20, h.state.spec.skylightCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `zero skylights are flagged damp`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(200))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(0))
        // 200/200×0.5 + (20−0)/20×0.5 = 0.5 + 0.5 = 1.0。
        assertEquals(1.0f, h.state.coolness, 1e-4f)
        assertTrue(h.state.damp)
        assertEquals(1, h.stats.dampCount)
        assertEquals(ReadingcryptoporticusMark.DAMP, h.lastMark)
        assertEquals(ReadingcryptoporticusStage.Degraded, h.stage)
    }

    @Test
    fun `one skylight is also damp but two skylights are not`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(200))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(1))
        assertTrue(h.state.damp)
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(2))
        assertFalse(h.state.damp)
        assertEquals(1, h.stats.dampCount)
    }

    @Test
    fun `repeating same length and skylights is idempotent`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(100))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(10))
        h.dispatch(ReadingcryptoporticusEvent.SetLength(100))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(10))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcryptoporticusMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.coolness, 1e-4f)
    }

    @Test
    fun `skylights before length is rejected and stays empty`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(10))
        assertEquals(ReadingcryptoporticusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcryptoporticusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(100))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(10))
        h.dispatch(ReadingcryptoporticusEvent.Reset)
        assertEquals(ReadingcryptoporticusStage.Empty, h.stage)
        assertEquals(0f, h.state.coolness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(260))
        h.dispatch(ReadingcryptoporticusEvent.SetLength(100))
        assertEquals(ReadingcryptoporticusStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(260))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(0))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(0))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["dampCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingcryptoporticusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(100))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(10))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设廊长、天窗未设取 0，阴凉 = 200/200×0.5 + (20−0)/20×0.5 = 1.0，不判潮湿。
    @Test
    fun `length only blends zero skylight part`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(200))
        assertEquals(1.0f, h.state.coolness, 1e-4f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `later length event keeps damp count without double count`() {
        val h = ReadingcryptoporticusHost()
        h.dispatch(ReadingcryptoporticusEvent.SetLength(50))
        h.dispatch(ReadingcryptoporticusEvent.SetSkylights(0))
        assertTrue(h.state.damp)
        h.dispatch(ReadingcryptoporticusEvent.SetLength(60))
        assertTrue(h.state.damp)
        assertEquals(1, h.stats.dampCount)
    }
}
