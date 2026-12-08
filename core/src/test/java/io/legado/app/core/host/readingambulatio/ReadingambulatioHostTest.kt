package io.legado.app.core.host.readingambulatio

import io.legado.app.core.host.readingambulatio.ReadingambulatioEvent
import io.legado.app.core.host.readingambulatio.ReadingambulatioMark
import io.legado.app.core.host.readingambulatio.ReadingambulatioStage
import io.legado.app.core.host.readingambulatio.ReadingambulatioHost
import io.legado.app.core.host.readingambulatio.ReadingambulatioStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 园径状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingambulatioHostTest {

    @Test
    fun `fresh host starts empty with zero calm and not open`() {
        val h = ReadingambulatioHost()
        assertEquals(ReadingambulatioStage.Empty, h.stage)
        assertEquals(0f, h.state.calm, 1e-6f)
        assertFalse(h.state.open)
    }

    @Test
    fun `set garden lands ready with configured garden`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(4250))
        assertEquals(ReadingambulatioStage.Ready, h.stage)
        assertEquals(4250, h.state.spec.gardenMm)
    }

    @Test
    fun `shortest garden and full hedges compute full calm`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(1500))
        h.dispatch(ReadingambulatioEvent.SetHedges(10))
        assertEquals(1f, h.state.calm, 1e-6f)
        assertEquals(ReadingambulatioStage.Ready, h.stage)
    }

    @Test
    fun `longest garden and no hedges compute zero calm`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(7000))
        h.dispatch(ReadingambulatioEvent.SetHedges(0))
        assertEquals(0f, h.state.calm, 1e-6f)
    }

    @Test
    fun `mid values compute half calm`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(4250))
        h.dispatch(ReadingambulatioEvent.SetHedges(5))
        assertEquals(0.5f, h.state.calm, 1e-6f)
    }

    @Test
    fun `garden below fifteen hundred and above seven thousand both clamp`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(1000))
        assertEquals(1500, h.state.spec.gardenMm)
        h.dispatch(ReadingambulatioEvent.SetGarden(8000))
        assertEquals(7000, h.state.spec.gardenMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `hedges below zero and above ten both clamp`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(4250))
        h.dispatch(ReadingambulatioEvent.SetHedges(-1))
        assertEquals(0, h.state.spec.hedges)
        h.dispatch(ReadingambulatioEvent.SetHedges(12))
        assertEquals(10, h.state.spec.hedges)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `long garden marks open and counts`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(6000))
        h.dispatch(ReadingambulatioEvent.SetHedges(0))
        assertTrue(h.state.open)
        assertEquals(1, h.stats.openCount)
        assertEquals(ReadingambulatioStage.Degraded, h.stage)
        // 主件 `onSetHedges`（ReadingambulatioHost.kt L155）未越界时 lastMark 落 PLAIN；绿篱事件覆盖了园径事件的 OPEN 标记。
        assertEquals(ReadingambulatioMark.PLAIN, h.lastMark)
    }

    @Test
    fun `garden at fifty five hundred stays not open`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(5500))
        h.dispatch(ReadingambulatioEvent.SetHedges(5))
        assertFalse(h.state.open)
        assertEquals(0, h.stats.openCount)
    }

    @Test
    fun `repeated same garden is idempotent and state unchanged`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(4250))
        val before = h.state.calm
        h.dispatch(ReadingambulatioEvent.SetGarden(4250))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingambulatioMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.calm, 1e-6f)
        assertEquals(4250, h.state.spec.gardenMm)
    }

    @Test
    fun `repeated same hedges is idempotent`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(4250))
        h.dispatch(ReadingambulatioEvent.SetHedges(5))
        h.dispatch(ReadingambulatioEvent.SetHedges(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(5, h.state.spec.hedges)
    }

    @Test
    fun `hedges before garden is rejected`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetHedges(5))
        assertEquals(ReadingambulatioStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingambulatioMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(1000))
        h.dispatch(ReadingambulatioEvent.SetHedges(12))
        h.dispatch(ReadingambulatioEvent.Reset)
        assertEquals(ReadingambulatioStage.Empty, h.stage)
        assertEquals(0, h.state.spec.gardenMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingambulatioHost()
        h.dispatch(ReadingambulatioEvent.SetGarden(1000))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingambulatioStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
