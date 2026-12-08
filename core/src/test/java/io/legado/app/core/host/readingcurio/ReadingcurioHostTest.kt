package io.legado.app.core.host.readingcurio

import io.legado.app.core.host.readingcurio.ReadingcurioEvent
import io.legado.app.core.host.readingcurio.ReadingcurioHost
import io.legado.app.core.host.readingcurio.ReadingcurioMark
import io.legado.app.core.host.readingcurio.ReadingcurioStage
import io.legado.app.core.host.readingcurio.ReadingcurioStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读珍玩柜状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcurioHostTest {

    @Test
    fun `fresh host starts empty with zero focus and no overexposure`() {
        val h = ReadingcurioHost()
        assertEquals(ReadingcurioStage.Empty, h.stage)
        assertEquals(0f, h.state.focus, 1e-4f)
        assertFalse(h.state.overexposed)
    }

    @Test
    fun `set shelves seeds condition and leaves host non empty`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(20))
        assertTrue(h.stage != ReadingcurioStage.Empty)
        assertEquals(20, h.state.spec.shelfCount)
    }

    @Test
    fun `full shelves and moderate spots land ready without overexposure`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(20))
        h.dispatch(ReadingcurioEvent.SetSpots(6))
        // 20/20×0.4 + 6/12×0.6 = 0.4 + 0.3 = 0.7，射灯 6 ≤ 9 不判过曝。
        assertEquals(0.7f, h.state.focus, 1e-4f)
        assertFalse(h.state.overexposed)
        assertEquals(ReadingcurioStage.Ready, h.stage)
    }

    @Test
    fun `focus blends shelves and spots parts`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(10))
        h.dispatch(ReadingcurioEvent.SetSpots(6))
        // 10/20×0.4 + 6/12×0.6 = 0.2 + 0.3 = 0.5。
        assertEquals(0.5f, h.state.focus, 1e-4f)
    }

    @Test
    fun `shelves below one clamps to one and counts clamped`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(0))
        assertEquals(1, h.state.spec.shelfCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcurioMark.CLAMPED, h.lastMark)
        assertEquals(ReadingcurioStage.Degraded, h.stage)
    }

    @Test
    fun `shelves above twenty clamps to twenty`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(25))
        assertEquals(20, h.state.spec.shelfCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `spots below zero clamps to zero`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(20))
        h.dispatch(ReadingcurioEvent.SetSpots(-2))
        assertEquals(0, h.state.spec.spotlightCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcurioMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `spots above twelve clamps to twelve`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(20))
        h.dispatch(ReadingcurioEvent.SetSpots(15))
        assertEquals(12, h.state.spec.spotlightCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `spots over nine are flagged overexposed`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(20))
        h.dispatch(ReadingcurioEvent.SetSpots(11))
        // 0.4 + 11/12×0.6 = 0.4 + 0.55 = 0.95。
        assertTrue(h.state.overexposed)
        assertEquals(1, h.stats.overexposedCount)
        assertEquals(ReadingcurioMark.OVEREXPOSED, h.lastMark)
        assertEquals(ReadingcurioStage.Degraded, h.stage)
    }

    @Test
    fun `spots exactly nine does not overexpose`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(20))
        h.dispatch(ReadingcurioEvent.SetSpots(9))
        // 0.4 + 9/12×0.6 = 0.4 + 0.45 = 0.85，严格大于才判过曝。
        assertEquals(0.85f, h.state.focus, 1e-4f)
        assertFalse(h.state.overexposed)
        assertEquals(0, h.stats.overexposedCount)
    }

    @Test
    fun `repeating same shelves and spots is idempotent`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(10))
        h.dispatch(ReadingcurioEvent.SetSpots(6))
        h.dispatch(ReadingcurioEvent.SetShelves(10))
        h.dispatch(ReadingcurioEvent.SetSpots(6))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcurioMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.focus, 1e-4f)
    }

    @Test
    fun `spots before shelves is rejected and stays empty`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetSpots(6))
        assertEquals(ReadingcurioStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcurioMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(20))
        h.dispatch(ReadingcurioEvent.SetSpots(6))
        h.dispatch(ReadingcurioEvent.Reset)
        assertEquals(ReadingcurioStage.Empty, h.stage)
        assertEquals(0f, h.state.focus, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(25))
        h.dispatch(ReadingcurioEvent.SetShelves(10))
        assertEquals(ReadingcurioStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(25))
        h.dispatch(ReadingcurioEvent.SetSpots(11))
        h.dispatch(ReadingcurioEvent.SetSpots(11))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["overexposedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingcurioStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(10))
        h.dispatch(ReadingcurioEvent.SetSpots(6))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设格架 20、射灯未设取 0，聚焦 = 20/20×0.4 + 0 = 0.4，不过曝。
    @Test
    fun `shelves only blends zero spot part`() {
        val h = ReadingcurioHost()
        h.dispatch(ReadingcurioEvent.SetShelves(20))
        assertEquals(0.4f, h.state.focus, 1e-4f)
        assertFalse(h.state.overexposed)
    }
}
