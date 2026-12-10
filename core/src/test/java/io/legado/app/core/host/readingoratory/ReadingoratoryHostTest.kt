package io.legado.app.core.host.readingoratory

import io.legado.app.core.host.readingoratory.ReadingoratoryEvent
import io.legado.app.core.host.readingoratory.ReadingoratoryHost
import io.legado.app.core.host.readingoratory.ReadingoratoryMark
import io.legado.app.core.host.readingoratory.ReadingoratoryStage
import io.legado.app.core.host.readingoratory.ReadingoratoryStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读祈祷室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingoratoryHostTest {

    @Test
    fun `fresh host starts empty with zero solitude and no dim`() {
        val h = ReadingoratoryHost()
        assertEquals(ReadingoratoryStage.Empty, h.stage)
        assertEquals(0f, h.state.solitude, 1e-4f)
        assertFalse(h.state.dim)
    }

    @Test
    fun `set niche seeds condition and leaves host non empty`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        assertTrue(h.stage != ReadingoratoryStage.Empty)
        assertEquals(800f, h.state.spec.nicheWidthMm, 1e-4f)
    }

    @Test
    fun `wide niche and bright candle land ready without dim`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(1600f))
        h.dispatch(ReadingoratoryEvent.SetLux(400f))
        // 1600/1600×0.4 + 400/400×0.6 = 0.4 + 0.6 = 1.0，不判昏暗。
        assertEquals(1f, h.state.solitude, 1e-4f)
        assertFalse(h.state.dim)
        assertEquals(ReadingoratoryStage.Ready, h.stage)
    }

    @Test
    fun `solitude blends niche and lux parts`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(200f))
        // 800/1600×0.4 + 200/400×0.6 = 0.2 + 0.3 = 0.5。
        assertEquals(0.5f, h.state.solitude, 1e-4f)
    }

    @Test
    fun `niche below four hundred clamps to four hundred and counts clamped`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(200f))
        assertEquals(400f, h.state.spec.nicheWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingoratoryMark.CLAMPED, h.lastMark)
        assertEquals(ReadingoratoryStage.Degraded, h.stage)
    }

    @Test
    fun `niche above sixteen hundred clamps to sixteen hundred`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(2000f))
        assertEquals(1600f, h.state.spec.nicheWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lux below ten clamps to ten`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(2f))
        assertEquals(10f, h.state.spec.candleLux, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingoratoryMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `lux above four hundred clamps to four hundred`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(500f))
        assertEquals(400f, h.state.spec.candleLux, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lux under sixty is flagged dim`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(30f))
        assertTrue(h.state.dim)
        assertEquals(1, h.stats.dimCount)
        assertEquals(ReadingoratoryMark.DIM, h.lastMark)
        assertEquals(ReadingoratoryStage.Degraded, h.stage)
    }

    @Test
    fun `lux exactly sixty does not dim`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(60f))
        assertFalse(h.state.dim)
        assertEquals(0, h.stats.dimCount)
    }

    @Test
    fun `lux just under sixty dims`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(59f))
        assertTrue(h.state.dim)
        assertEquals(1, h.stats.dimCount)
    }

    @Test
    fun `repeating same niche and lux is idempotent`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(200f))
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(200f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingoratoryMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.solitude, 1e-4f)
    }

    @Test
    fun `lux before niche is rejected and stays empty`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetLux(200f))
        assertEquals(ReadingoratoryStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingoratoryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite niche enters failed and later events are rejected`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetNiche(Float.NaN))
        assertEquals(ReadingoratoryStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingoratoryEvent.SetLux(200f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingoratoryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite lux enters failed`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(Float.POSITIVE_INFINITY))
        assertEquals(ReadingoratoryStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(200f))
        h.dispatch(ReadingoratoryEvent.Reset)
        assertEquals(ReadingoratoryStage.Empty, h.stage)
        assertEquals(0f, h.state.solitude, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(2000f))
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        assertEquals(ReadingoratoryStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(2000f))
        h.dispatch(ReadingoratoryEvent.SetLux(30f))
        h.dispatch(ReadingoratoryEvent.SetLux(30f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["dimCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingoratoryStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设龛位 + 设烛照度两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(800f))
        h.dispatch(ReadingoratoryEvent.SetLux(200f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设龛位下限 400、烛光未设取 10，专注度 = 400/1600×0.4 + 10/400×0.6 = 0.115，未设烛光不判昏暗。
    @Test
    fun `niche only blends minimum lux part`() {
        val h = ReadingoratoryHost()
        h.dispatch(ReadingoratoryEvent.SetNiche(400f))
        assertEquals(0.115f, h.state.solitude, 1e-4f)
        assertFalse(h.state.dim)
    }
}
