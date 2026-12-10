package io.legado.app.core.host.astrocalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 干支换算单测：正例（年干支、月干支顺推）/ 边界（立春当天、岁末）/
 * 非法（月序日序越界、空输入、源缺失、复位）三类齐，断言均为具体值。
 */
class AstrocalcHostTest {

    private fun hostWith(vararg items: CalcSource): AstrocalcHost {
        val h = AstrocalcHost()
        h.dispatch(AstrocalcEvent.DataReady(items.toList()))
        return h
    }

    private fun src(year: Int, month: Int, day: Int) = CalcSource(year = year, month = month, day = day)

    @Test
    fun `after lichun february day ten gives year jiachen month dingmao`() {
        val h = hostWith(src(2024, 2, 10))
        assertEquals(CalcStage.Ready, h.stage)
        val e = h.state.entries.first()
        assertEquals("甲辰", e.yearGanzhi.combined)
        assertEquals("丁卯", e.monthGanzhi.combined)
        assertFalse(e.corrected)
    }

    @Test
    fun `january twentieth rolls back to prior year guimao`() {
        val h = hostWith(src(2024, 1, 20))
        val e = h.state.entries.first()
        assertTrue(e.corrected)
        assertEquals(2023, e.adjustedYear)
        assertEquals("癸卯", e.yearGanzhi.combined)
        assertEquals("乙丑", e.monthGanzhi.combined)
        assertEquals(1, h.state.correctedCount)
    }

    @Test
    fun `february third still before lichun maps to chou month`() {
        val h = hostWith(src(2024, 2, 3))
        assertTrue(h.state.entries.first().corrected)
        assertEquals("乙丑", h.state.entries.first().monthGanzhi.combined)
    }

    @Test
    fun `june fifteenth maps xinwei month`() {
        val h = hostWith(src(2024, 6, 15))
        assertEquals("辛未", h.state.entries.first().monthGanzhi.combined)
    }

    @Test
    fun `december twenty fifth maps yichou month`() {
        val h = hostWith(src(2023, 12, 25))
        assertEquals("乙丑", h.state.entries.first().monthGanzhi.combined)
        assertFalse(h.state.entries.first().corrected)
    }

    @Test
    fun `lichun day itself counts after boundary`() {
        val h = hostWith(src(2024, 2, 4))
        assertFalse(h.state.entries.first().corrected)
        assertEquals("丁卯", h.state.entries.first().monthGanzhi.combined)
    }

    @Test
    fun `month thirteen rejected`() {
        val h = hostWith(src(2024, 13, 1))
        assertTrue(h.state.entries.isEmpty())
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CalcStage.Empty, h.stage)
    }

    @Test
    fun `day thirty two rejected`() {
        val h = hostWith(src(2024, 5, 32))
        assertTrue(h.state.entries.isEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `month zero rejected`() {
        val h = hostWith(src(2024, 0, 10))
        assertTrue(h.state.entries.isEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `mixed valid and invalid degrades`() {
        val h = hostWith(src(2024, 3, 18), src(2024, 9, 40))
        assertEquals(1, h.state.entries.size)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CalcStage.Degraded, h.stage)
    }

    @Test
    fun `empty date list settles empty`() {
        val h = AstrocalcHost()
        h.dispatch(AstrocalcEvent.DataReady(emptyList()))
        assertEquals(CalcStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(src(2024, 3, 18))
        h.dispatch(AstrocalcEvent.DataMissing("历法表断了"))
        assertEquals(CalcStage.Failed, h.stage)
        assertEquals("历法表断了", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears entries back to empty`() {
        val h = hostWith(src(2024, 3, 18), src(2024, 7, 1))
        h.dispatch(AstrocalcEvent.Reset)
        assertEquals(CalcStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.validCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(src(2024, 1, 15), src(2024, 13, 1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        val empty = AstrocalcStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `last mark tracks stage and reason clears on ready`() {
        val ready = hostWith(src(2024, 2, 10))
        assertEquals(CalcMark.PLAIN, ready.lastMark)
        assertEquals(null, ready.reason)

        val degraded = hostWith(src(2024, 3, 18), src(2024, 9, 40))
        assertEquals(CalcMark.DEGRADED, degraded.lastMark)

        val failed = hostWith(src(2024, 3, 18))
        failed.dispatch(AstrocalcEvent.DataMissing("历法表断了"))
        assertEquals(CalcMark.INVALID, failed.lastMark)
        assertEquals("历法表断了", failed.reason)
    }

    @Test
    fun `event total accumulates across dispatches and zero branches stay zero`() {
        val h = hostWith(src(2024, 3, 18))
        h.dispatch(AstrocalcEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["dedupedCount"])
        assertEquals(0, snap["unknownCount"])
    }

    @Test
    fun `reset after missing data clears reason and plain mark`() {
        val h = hostWith(src(2024, 3, 18))
        h.dispatch(AstrocalcEvent.DataMissing("历法表断了"))
        h.dispatch(AstrocalcEvent.Reset)
        assertEquals(CalcStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(CalcMark.PLAIN, h.lastMark)
    }
}
