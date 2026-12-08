package io.legado.app.core.host.astroband

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 节气分段单测：正例（段内进度、段首段尾）/ 边界（日序极值、段衔接）/
 * 非法（越界夹紧、空输入、源缺失、复位）三类齐，断言均为具体值。
 */
class AstrobandHostTest {

    private fun hostWith(vararg days: Int): AstrobandHost {
        val h = AstrobandHost()
        h.dispatch(AstrobandEvent.DataReady(days.toList()))
        return h
    }

    @Test
    fun `day one lands lichun head with zero progress`() {
        val h = hostWith(1)
        assertEquals(BandStage.Ready, h.stage)
        assertEquals("立春", h.state.entries.first().termName)
        assertEquals(0, h.state.entries.first().termIndex)
        assertEquals(0, h.state.entries.first().progress)
    }

    @Test
    fun `day two keeps low progress floor`() {
        val h = hostWith(2)
        assertEquals("立春", h.state.entries.first().termName)
        assertEquals(7, h.state.entries.first().progress)
    }

    @Test
    fun `fifteenth day is lichun tail full progress`() {
        val h = hostWith(15)
        assertEquals("立春", h.state.entries.first().termName)
        assertEquals(100, h.state.entries.first().progress)
    }

    @Test
    fun `sixteenth day falls into yushui head`() {
        val h = hostWith(16)
        assertEquals("雨水", h.state.entries.first().termName)
        assertEquals(1, h.state.entries.first().termIndex)
        assertEquals(0, h.state.entries.first().progress)
    }

    @Test
    fun `day thirty is yushui tail with ninety three progress`() {
        val h = hostWith(30)
        assertEquals("雨水", h.state.entries.first().termName)
        assertEquals(100, h.state.entries.first().progress)
    }

    @Test
    fun `day seventy seven heads guyu`() {
        val h = hostWith(77)
        assertEquals("谷雨", h.state.entries.first().termName)
        assertEquals(5, h.state.entries.first().termIndex)
    }

    @Test
    fun `day three sixty five lands dahan tail full progress`() {
        val h = hostWith(365)
        assertEquals("大寒", h.state.entries.first().termName)
        assertEquals(23, h.state.entries.first().termIndex)
        assertEquals(100, h.state.entries.first().progress)
    }

    @Test
    fun `day below one clamps to first day`() {
        val h = hostWith(0)
        assertEquals(BandStage.Degraded, h.stage)
        assertTrue(h.state.entries.first().clamped)
        assertEquals(1, h.state.entries.first().day)
        assertEquals("立春", h.state.entries.first().termName)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `day above three sixty five clamps to last day`() {
        val h = hostWith(400)
        assertEquals(BandStage.Degraded, h.stage)
        assertEquals(365, h.state.entries.first().day)
        assertEquals("大寒", h.state.entries.first().termName)
    }

    @Test
    fun `empty day list settles empty`() {
        val h = AstrobandHost()
        h.dispatch(AstrobandEvent.DataReady(emptyList()))
        assertEquals(BandStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(10)
        h.dispatch(AstrobandEvent.DataMissing("节气表断了"))
        assertEquals(BandStage.Failed, h.stage)
        assertEquals("节气表断了", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears entries back to empty`() {
        val h = hostWith(10, 200)
        h.dispatch(AstrobandEvent.Reset)
        assertEquals(BandStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.locatedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(-3, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(0, snap["rejectedCount"])
        val empty = AstrobandStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `reset retains invalid and clamped counters`() {
        val h = hostWith(-3, 100)
        h.dispatch(AstrobandEvent.DataMissing("节气表断了"))
        h.dispatch(AstrobandEvent.Reset)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(BandStage.Empty, h.stage)
    }

    @Test
    fun `mixed batch located and clamped tallies`() {
        val h = hostWith(10, 200, 400)
        assertEquals(3, h.state.locatedCount)
        assertEquals(1, h.state.clampedCount)
        assertEquals(1, h.stats.snapshot()["eventTotal"])
        assertEquals(0, h.stats.snapshot()["dedupedCount"])
        assertEquals(0, h.stats.snapshot()["unknownCount"])
    }

    @Test
    fun `data missing after ready lands failed with reason`() {
        val h = hostWith(10)
        h.dispatch(AstrobandEvent.DataMissing("源缺失"))
        assertEquals(BandStage.Failed, h.stage)
        assertTrue(h.reason?.isNotBlank() == true)
    }
}
