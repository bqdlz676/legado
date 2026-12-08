package io.legado.app.core.host.readingbasilica3

import io.legado.app.core.host.readingbasilica3.Readingbasilica3Event
import io.legado.app.core.host.readingbasilica3.ReadingBasilica3Host
import io.legado.app.core.host.readingbasilica3.ReadingBasilica3Mark
import io.legado.app.core.host.readingbasilica3.ReadingBasilica3Stage
import io.legado.app.core.host.readingbasilica3.ReadingBasilica3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 巴西利卡状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingBasilica3HostTest {

    @Test
    fun `fresh host starts empty with zero processional and not low`() {
        val h = ReadingBasilica3Host()
        assertEquals(ReadingBasilica3Stage.Empty, h.stage)
        assertEquals(0f, h.state.processional, 1e-6f)
        assertFalse(h.state.low)
    }

    @Test
    fun `set apses lands ready with configured apses`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(1))
        assertEquals(ReadingBasilica3Stage.Ready, h.stage)
        assertEquals(1, h.state.spec.apses)
    }

    @Test
    fun `three apses and full nave computes full processional`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        h.dispatch(Readingbasilica3Event.SetNave(26000))
        assertEquals(1f, h.state.processional, 1e-6f)
        assertEquals(ReadingBasilica3Stage.Ready, h.stage)
    }

    @Test
    fun `zero apses and small nave computes baseline processional`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(0))
        h.dispatch(Readingbasilica3Event.SetNave(8000))
        assertEquals(0.2154f, h.state.processional, 1e-3f)
    }

    @Test
    fun `mid values compute halfway processional`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(1))
        h.dispatch(Readingbasilica3Event.SetNave(17000))
        assertEquals(0.5577f, h.state.processional, 1e-3f)
    }

    @Test
    fun `apses below zero and above three both clamp`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(-1))
        assertEquals(0, h.state.spec.apses)
        h.dispatch(Readingbasilica3Event.SetApses(5))
        assertEquals(3, h.state.spec.apses)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingBasilica3Stage.Degraded, h.stage)
    }

    @Test
    fun `nave below eight thousand and above twenty six thousand both clamp`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        h.dispatch(Readingbasilica3Event.SetNave(4000))
        assertEquals(8000, h.state.spec.naveMm)
        h.dispatch(Readingbasilica3Event.SetNave(30000))
        assertEquals(26000, h.state.spec.naveMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `nave ten thousand marks low and counts`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        h.dispatch(Readingbasilica3Event.SetNave(10000))
        assertTrue(h.state.low)
        assertEquals(1, h.stats.lowCount)
        assertEquals(ReadingBasilica3Stage.Degraded, h.stage)
        assertEquals(ReadingBasilica3Mark.LOW, h.lastMark)
    }

    @Test
    fun `nave eleven thousand stays not low`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        h.dispatch(Readingbasilica3Event.SetNave(11000))
        assertFalse(h.state.low)
        assertEquals(0, h.stats.lowCount)
    }

    @Test
    fun `repeated same apses is idempotent and state unchanged`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        val before = h.state.processional
        h.dispatch(Readingbasilica3Event.SetApses(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingBasilica3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.processional, 1e-6f)
        assertEquals(3, h.state.spec.apses)
    }

    @Test
    fun `repeated same nave is idempotent`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        h.dispatch(Readingbasilica3Event.SetNave(17000))
        h.dispatch(Readingbasilica3Event.SetNave(17000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(17000, h.state.spec.naveMm)
    }

    @Test
    fun `nave before apses is rejected and stays empty`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetNave(17000))
        assertEquals(ReadingBasilica3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(ReadingBasilica3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `second rejected event still counts rejection without success`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetNave(10000))
        h.dispatch(Readingbasilica3Event.SetNave(11000))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(0, h.state.spec.naveMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(-1))
        h.dispatch(Readingbasilica3Event.SetNave(30000))
        h.dispatch(Readingbasilica3Event.Reset)
        assertEquals(ReadingBasilica3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.apses)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingBasilica3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `apses only leaves processional zero and low false under guard`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        assertEquals(ReadingBasilica3Stage.Ready, h.stage)
        assertEquals(0f, h.state.processional, 1e-6f)
        assertFalse(h.state.low)
    }

    @Test
    fun `moving nave off threshold clears snapshot flag`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(1))
        h.dispatch(Readingbasilica3Event.SetNave(10000))
        assertTrue(h.state.low)
        h.dispatch(Readingbasilica3Event.SetNave(11000))
        assertFalse(h.state.low)
        assertEquals(1, h.stats.lowCount)
    }

    @Test
    fun `nave below lower bound clamps to eight thousand and still counts low`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        h.dispatch(Readingbasilica3Event.SetNave(4000))
        assertEquals(8000, h.state.spec.naveMm)
        assertTrue(h.state.low)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.lowCount)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        h.dispatch(Readingbasilica3Event.SetNave(17000))
        h.dispatch(Readingbasilica3Event.SetNave(17000))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `processional partial concrete with low nave`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        h.dispatch(Readingbasilica3Event.SetNave(8000))
        assertEquals(0.51538f, h.state.processional, 1e-3f)
        assertTrue(h.state.low)
    }

    @Test
    fun `repeated apses event does not re-count low`() {
        val h = ReadingBasilica3Host()
        h.dispatch(Readingbasilica3Event.SetApses(3))
        h.dispatch(Readingbasilica3Event.SetNave(10000))
        assertTrue(h.state.low)
        assertEquals(1, h.stats.lowCount)
        h.dispatch(Readingbasilica3Event.SetApses(2))
        assertTrue(h.state.low)
        assertEquals(1, h.stats.lowCount)
    }
}
