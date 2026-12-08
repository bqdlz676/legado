package io.legado.app.core.host.readingephebeum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 练技厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingephebeumHostTest {

    @Test
    fun `fresh host starts empty with zero intensity and no overloaded`() {
        val h = ReadingephebeumHost()
        assertEquals(ReadingephebeumStage.Empty, h.stage)
        assertEquals(0f, h.state.intensity, 1e-4f)
        assertFalse(h.state.overloaded)
    }

    @Test
    fun `set stations seeds condition and lands ready`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        assertEquals(ReadingephebeumStage.Ready, h.stage)
        assertEquals(24, h.state.spec.stations)
    }

    @Test
    fun `standard stations and drills compute half intensity without overloaded`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(10))
        // 24/48×0.45 + 10/20×0.55 = 0.225 + 0.275 = 0.5；10 > 16 不成立，不过载。
        assertEquals(0.5f, h.state.intensity, 1e-4f)
        assertFalse(h.state.overloaded)
        assertEquals(ReadingephebeumStage.Ready, h.stage)
    }

    @Test
    fun `stations below one clamps to one and above forty eight clamps to forty eight`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(0))
        assertEquals(1, h.state.spec.stations)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingephebeumEvent.SetStations(60))
        assertEquals(48, h.state.spec.stations)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `drills below zero clamps to zero and above twenty clamps to twenty`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(-3))
        assertEquals(0, h.state.spec.drillRounds)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingephebeumEvent.SetDrills(30))
        assertEquals(20, h.state.spec.drillRounds)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy drills mark overloaded and degrades`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(19))
        // 19 > 16，判过载档。
        assertTrue(h.state.overloaded)
        assertEquals(1, h.stats.overloadedCount)
        assertEquals(ReadingephebeumMark.OVERLOADED, h.lastMark)
        assertEquals(ReadingephebeumStage.Degraded, h.stage)
    }

    @Test
    fun `drills exactly sixteen does not overload and seventeen overloads`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(16))
        // 严格大于 16 才过载，16 临界值不过载。
        assertFalse(h.state.overloaded)
        h.dispatch(ReadingephebeumEvent.SetDrills(17))
        assertTrue(h.state.overloaded)
    }

    @Test
    fun `stations event reads back overloaded without double counting`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(19))
        h.dispatch(ReadingephebeumEvent.SetStations(30))
        assertTrue(h.state.overloaded)
        assertEquals(1, h.stats.overloadedCount)
        assertEquals(ReadingephebeumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `intensity never exceeds one even at full stations and top drills`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(48))
        h.dispatch(ReadingephebeumEvent.SetDrills(20))
        assertTrue(h.state.intensity <= 1f)
        assertEquals(1f, h.state.intensity, 1e-4f)
    }

    @Test
    fun `repeating same stations and drills is idempotent`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(10))
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(10))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingephebeumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.intensity, 1e-4f)
    }

    @Test
    fun `drills before stations is rejected and stays empty`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetDrills(10))
        assertEquals(ReadingephebeumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingephebeumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `lowering drills out of gate clears overloaded flag but keeps degraded sticky`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(19))
        h.dispatch(ReadingephebeumEvent.SetDrills(6))
        assertFalse(h.state.overloaded)
        assertEquals(ReadingephebeumStage.Degraded, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(10))
        h.dispatch(ReadingephebeumEvent.Reset)
        assertEquals(ReadingephebeumStage.Empty, h.stage)
        assertEquals(0f, h.state.intensity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(0))
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        assertEquals(ReadingephebeumStage.Degraded, h.stage)
        assertEquals(24, h.state.spec.stations)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(10))
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingephebeumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设练习位 + 设轮次两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(24))
        h.dispatch(ReadingephebeumEvent.SetDrills(10))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设练习位 48、轮次未设取 0，强度 = 48/48×0.45 + 0/20×0.55 = 0.45，不过载。
    @Test
    fun `stations only blends zero drill part`() {
        val h = ReadingephebeumHost()
        h.dispatch(ReadingephebeumEvent.SetStations(48))
        assertEquals(0.45f, h.state.intensity, 1e-4f)
        assertFalse(h.state.overloaded)
    }
}
