package io.legado.app.core.host.readingcharta

import io.legado.app.core.host.readingcharta.ReadingchartaEvent
import io.legado.app.core.host.readingcharta.ReadingchartaHost
import io.legado.app.core.host.readingcharta.ReadingchartaMark
import io.legado.app.core.host.readingcharta.ReadingchartaStage
import io.legado.app.core.host.readingcharta.ReadingchartaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纸卷状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingchartaHostTest {

    @Test
    fun `fresh host starts empty with zero tidy and not tangled`() {
        val h = ReadingchartaHost()
        assertEquals(ReadingchartaStage.Empty, h.stage)
        assertEquals(0f, h.state.tidy, 1e-6f)
        assertFalse(h.state.tangled)
    }

    @Test
    fun `set sheets lands ready with configured sheet count`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(20))
        assertEquals(ReadingchartaStage.Ready, h.stage)
        assertEquals(20, h.state.spec.sheets)
    }

    @Test
    fun `full rack and single sheet compute full tidy`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(1))
        h.dispatch(ReadingchartaEvent.SetRack(1200))
        assertEquals(1f, h.state.tidy, 1e-6f)
        assertEquals(ReadingchartaStage.Ready, h.stage)
    }

    @Test
    fun `narrow rack and full sheets compute low tidy`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(40))
        h.dispatch(ReadingchartaEvent.SetRack(300))
        assertEquals(0.15f, h.state.tidy, 1e-3f)
    }

    @Test
    fun `mid values compute mid tidy`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(20))
        h.dispatch(ReadingchartaEvent.SetRack(750))
        assertEquals(0.5801f, h.state.tidy, 1e-3f)
    }

    @Test
    fun `sheets below one and above forty both clamp`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(0))
        assertEquals(1, h.state.spec.sheets)
        h.dispatch(ReadingchartaEvent.SetSheets(48))
        assertEquals(40, h.state.spec.sheets)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingchartaStage.Degraded, h.stage)
    }

    @Test
    fun `rack below three hundred and above twelve hundred both clamp`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(20))
        h.dispatch(ReadingchartaEvent.SetRack(200))
        assertEquals(300, h.state.spec.rackMm)
        h.dispatch(ReadingchartaEvent.SetRack(1500))
        assertEquals(1200, h.state.spec.rackMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow rack marks tangled and counts`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(20))
        h.dispatch(ReadingchartaEvent.SetRack(400))
        assertTrue(h.state.tangled)
        assertEquals(1, h.stats.tangledCount)
        assertEquals(ReadingchartaStage.Degraded, h.stage)
        assertEquals(ReadingchartaMark.TANGLED, h.lastMark)
    }

    @Test
    fun `rack at four hundred fifty stays not tangled`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(20))
        h.dispatch(ReadingchartaEvent.SetRack(450))
        assertFalse(h.state.tangled)
        assertEquals(0, h.stats.tangledCount)
    }

    @Test
    fun `repeated same sheets is idempotent and state unchanged`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(20))
        val before = h.state.tidy
        h.dispatch(ReadingchartaEvent.SetSheets(20))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingchartaMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.tidy, 1e-6f)
        assertEquals(20, h.state.spec.sheets)
    }

    @Test
    fun `repeated same rack is idempotent`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(20))
        h.dispatch(ReadingchartaEvent.SetRack(750))
        h.dispatch(ReadingchartaEvent.SetRack(750))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(750, h.state.spec.rackMm)
    }

    @Test
    fun `rack before sheets is rejected and stays empty`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetRack(750))
        assertEquals(ReadingchartaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingchartaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(0))
        h.dispatch(ReadingchartaEvent.SetRack(200))
        h.dispatch(ReadingchartaEvent.Reset)
        assertEquals(ReadingchartaStage.Empty, h.stage)
        assertEquals(0, h.state.spec.sheets)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingchartaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(20))
        h.dispatch(ReadingchartaEvent.SetRack(750))
        h.dispatch(ReadingchartaEvent.SetRack(750))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `tangled clears when rack widens`() {
        val h = ReadingchartaHost()
        h.dispatch(ReadingchartaEvent.SetSheets(20))
        h.dispatch(ReadingchartaEvent.SetRack(400))
        assertTrue(h.state.tangled)
        h.dispatch(ReadingchartaEvent.SetRack(750))
        assertFalse(h.state.tangled)
        assertEquals(1, h.stats.tangledCount)
        assertEquals(0.5801f, h.state.tidy, 1e-3f)
        assertEquals(ReadingchartaStage.Degraded, h.stage)
    }
}
