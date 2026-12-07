package io.legado.app.core.host.ringtick

import io.legado.app.core.host.ringtick.RingtickEvent
import io.legado.app.core.host.ringtick.RingtickMark
import io.legado.app.core.host.ringtick.RingtickStage
import io.legado.app.core.host.ringtick.RingtickStats
import io.legado.app.core.host.ringtick.RingtickHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刻度分布单测：章数、周长、角位、主次刻度全部断言具体整数值。
 */
class RingtickHostTest {

    private fun hostWith(chapterCount: Int, perimeterPx: Int = 1000): RingtickHost {
        val h = RingtickHost()
        h.dispatch(RingtickEvent.SetSpec(chapterCount, perimeterPx))
        return h
    }

    @Test
    fun `fresh host starts empty`() {
        val h = RingtickHost()
        assertEquals(RingtickStage.Empty, h.stage)
        assertTrue(h.state.slots.isEmpty())
    }

    @Test
    fun `ten chapters produce ten slots and thirty six degree spacing`() {
        val h = hostWith(10)
        assertEquals(10, h.state.slots.size)
        assertEquals(36, h.state.spacingDegrees)
    }

    @Test
    fun `major ticks fall every two chapters for ten chapters`() {
        val h = hostWith(10)
        assertEquals(2, h.state.majorEvery)
        val majorIndexes = h.state.slots.filter { it.major }.map { it.index }
        assertEquals(listOf(0, 2, 4, 6, 8), majorIndexes)
        assertEquals(5, h.stats.majorCount)
    }

    @Test
    fun `pixel spacing derives from perimeter and angle spacing`() {
        val h = hostWith(10, 1000)
        assertEquals(100, h.state.spacingPx)
    }

    @Test
    fun `single chapter draws one major tick at zero degree`() {
        val h = hostWith(1)
        assertEquals(1, h.state.slots.size)
        assertEquals(0, h.state.slots[0].angleDeg)
        assertTrue(h.state.slots[0].major)
    }

    @Test
    fun `zero chapter count lands empty invalid`() {
        val h = RingtickHost()
        h.dispatch(RingtickEvent.SetSpec(0, 1000))
        assertEquals(RingtickStage.Empty, h.stage)
        assertEquals(RingtickMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative chapter count lands empty invalid`() {
        val h = RingtickHost()
        h.dispatch(RingtickEvent.SetSpec(-3, 1000))
        assertEquals(RingtickStage.Empty, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `missing perimeter degrades and pixel spacing falls back to zero`() {
        val h = hostWith(10, 0)
        assertEquals(RingtickStage.Degraded, h.stage)
        assertEquals(RingtickMark.DEGRADED_PERIMETER, h.lastMark)
        assertEquals(0, h.state.spacingPx)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `all slot angles stay inside circle and ascend`() {
        val h = hostWith(12)
        h.state.slots.forEach { slot ->
            assertTrue(slot.angleDeg >= 0)
            assertTrue(slot.angleDeg < 360)
        }
        val angles = h.state.slots.map { it.angleDeg }
        assertEquals(angles, angles.sorted())
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(10)
        h.dispatch(RingtickEvent.DataMissing("章节目录源断了"))
        assertEquals(RingtickStage.Failed, h.stage)
        assertEquals("章节目录源断了", h.reason)
    }

    @Test
    fun `reset restores empty state`() {
        val h = hostWith(10)
        h.dispatch(RingtickEvent.Reset)
        assertEquals(RingtickStage.Empty, h.stage)
        assertTrue(h.state.slots.isEmpty())
    }

    @Test
    fun `seven chapters floor spacing to fifty one degrees`() {
        val h = hostWith(7)
        assertEquals(51, h.state.spacingDegrees)
        assertEquals(0, h.state.slots[0].angleDeg)
        assertEquals(51, h.state.slots[1].angleDeg)
        assertEquals(2, h.state.majorEvery)
    }

    @Test
    fun `seven chapter major ticks are zero two four six`() {
        val h = hostWith(7)
        val majorIndexes = h.state.slots.filter { it.major }.map { it.index }
        assertEquals(listOf(0, 2, 4, 6), majorIndexes)
        assertEquals(4, h.stats.majorCount)
    }

    @Test
    fun `stats snapshot counters and empty baseline all zero`() {
        val h = hostWith(10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val empty = RingtickStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }
}
