package io.legado.app.core.host.readingcartularium

import io.legado.app.core.host.readingcartularium.ReadingcartulariumEvent
import io.legado.app.core.host.readingcartularium.ReadingcartulariumHost
import io.legado.app.core.host.readingcartularium.ReadingcartulariumMark
import io.legado.app.core.host.readingcartularium.ReadingcartulariumStage
import io.legado.app.core.host.readingcartularium.ReadingcartulariumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 档案房状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcartulariumHostTest {

    @Test
    fun `fresh host starts empty with zero hit rate and not missing`() {
        val h = ReadingcartulariumHost()
        assertEquals(ReadingcartulariumStage.Empty, h.stage)
        assertEquals(0f, h.state.hitRate, 1e-6f)
        assertFalse(h.state.missingFile)
    }

    @Test
    fun `set cabinets lands ready with configured cabinets`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(30))
        assertEquals(ReadingcartulariumStage.Ready, h.stage)
        assertEquals(30, h.state.spec.cabinets)
    }

    @Test
    fun `full cabinets and narrow range computes near full hit rate`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(140))
        h.dispatch(ReadingcartulariumEvent.SetRange(1))
        assertEquals(0.998f, h.state.hitRate, 1e-6f)
        assertEquals(ReadingcartulariumStage.Ready, h.stage)
    }

    @Test
    fun `few cabinets and wide range computes near zero hit rate`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(1))
        h.dispatch(ReadingcartulariumEvent.SetRange(200))
        assertEquals(0.6f / 140f, h.state.hitRate, 1e-6f)
    }

    @Test
    fun `mid values compute half hit rate`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(70))
        h.dispatch(ReadingcartulariumEvent.SetRange(100))
        assertEquals(0.5f, h.state.hitRate, 1e-6f)
    }

    @Test
    fun `cabinets below one and above one forty both clamp`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(-4))
        assertEquals(1, h.state.spec.cabinets)
        h.dispatch(ReadingcartulariumEvent.SetCabinets(300))
        assertEquals(140, h.state.spec.cabinets)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingcartulariumStage.Degraded, h.stage)
    }

    @Test
    fun `range below one and above two hundred both clamp`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(30))
        h.dispatch(ReadingcartulariumEvent.SetRange(0))
        assertEquals(1, h.state.spec.yearRange)
        h.dispatch(ReadingcartulariumEvent.SetRange(420))
        assertEquals(200, h.state.spec.yearRange)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `few cabinets and wide range marks missing and counts`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(1))
        h.dispatch(ReadingcartulariumEvent.SetRange(200))
        assertTrue(h.state.missingFile)
        assertEquals(1, h.stats.missingCount)
        assertEquals(ReadingcartulariumStage.Degraded, h.stage)
        assertEquals(ReadingcartulariumMark.MISSING, h.lastMark)
    }

    @Test
    fun `equality boundary stays not missing`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(10))
        h.dispatch(ReadingcartulariumEvent.SetRange(50))
        assertFalse(h.state.missingFile)
        assertEquals(0, h.stats.missingCount)
    }

    @Test
    fun `repeated same cabinets is idempotent and state unchanged`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(30))
        val before = h.state.hitRate
        h.dispatch(ReadingcartulariumEvent.SetCabinets(30))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingcartulariumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.hitRate, 1e-6f)
        assertEquals(30, h.state.spec.cabinets)
    }

    @Test
    fun `repeated same range is idempotent`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(30))
        h.dispatch(ReadingcartulariumEvent.SetRange(80))
        h.dispatch(ReadingcartulariumEvent.SetRange(80))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(80, h.state.spec.yearRange)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(-4))
        h.dispatch(ReadingcartulariumEvent.SetRange(420))
        h.dispatch(ReadingcartulariumEvent.Reset)
        assertEquals(ReadingcartulariumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.cabinets)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `adding cabinets clears missing flag though degraded latch holds`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(1))
        h.dispatch(ReadingcartulariumEvent.SetRange(200))
        assertTrue(h.state.missingFile)
        h.dispatch(ReadingcartulariumEvent.SetCabinets(40))
        assertFalse(h.state.missingFile)
        assertEquals(1, h.stats.missingCount)
        assertEquals(ReadingcartulariumStage.Degraded, h.stage)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(-4))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingcartulariumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(30))
        h.dispatch(ReadingcartulariumEvent.SetRange(80))
        h.dispatch(ReadingcartulariumEvent.SetRange(80))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `missing clears when range narrows`() {
        val h = ReadingcartulariumHost()
        h.dispatch(ReadingcartulariumEvent.SetCabinets(1))
        h.dispatch(ReadingcartulariumEvent.SetRange(200))
        assertTrue(h.state.missingFile)
        h.dispatch(ReadingcartulariumEvent.SetRange(5))
        assertFalse(h.state.missingFile)
        assertEquals(1, h.stats.missingCount)
        assertEquals(ReadingcartulariumStage.Degraded, h.stage)
    }
}
