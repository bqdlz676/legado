package io.legado.app.core.host.readingcapitulum

import io.legado.app.core.host.readingcapitulum.ReadingcapitulumEvent
import io.legado.app.core.host.readingcapitulum.ReadingcapitulumHost
import io.legado.app.core.host.readingcapitulum.ReadingcapitulumMark
import io.legado.app.core.host.readingcapitulum.ReadingcapitulumStage
import io.legado.app.core.host.readingcapitulum.ReadingcapitulumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 议事厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcapitulumHostTest {

    @Test
    fun `fresh host is empty with zero consensus`() {
        val h = ReadingcapitulumHost()
        assertEquals(ReadingcapitulumStage.Empty, h.stage)
        assertEquals(0f, h.state.consensus, 1e-6f)
        assertEquals(false, h.state.deadlock)
    }

    @Test
    fun `set normal rings lands ready`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        assertEquals(ReadingcapitulumStage.Ready, h.stage)
        assertEquals(3, h.state.spec.seatRings)
    }

    @Test
    fun `rings below lower bound clamps to one`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(0))
        assertEquals(1, h.state.spec.seatRings)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcapitulumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingcapitulumStage.Degraded, h.stage)
    }

    @Test
    fun `rings above upper bound clamps to eight`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(12))
        assertEquals(8, h.state.spec.seatRings)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `minutes below lower bound clamps to fifteen`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(5))
        assertEquals(15, h.state.spec.sessionMinutes)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `minutes above upper bound clamps to two forty`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(300))
        assertEquals(240, h.state.spec.sessionMinutes)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `minutes above one eighty marks deadlock`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(200))
        assertEquals(true, h.state.deadlock)
        assertEquals(1, h.stats.deadlockCount)
        assertEquals(ReadingcapitulumMark.DEADLOCK, h.lastMark)
        assertEquals(ReadingcapitulumStage.Degraded, h.stage)
    }

    @Test
    fun `minutes equal one eighty does not mark deadlock`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(180))
        assertEquals(false, h.state.deadlock)
        assertEquals(0, h.stats.deadlockCount)
    }

    @Test
    fun `full extent yields consensus one`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(1))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(240))
        assertEquals(1f, h.state.consensus, 1e-6f)
    }

    @Test
    fun `worst rings and short session yields low consensus`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(8))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(15))
        val expected = 15f / 240f * 0.5f
        assertEquals(expected, h.state.consensus, 1e-6f)
        assertTrue(h.state.consensus < 0.1f)
    }

    @Test
    fun `repeated same rings and minutes counts idempotent`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(60))
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(ReadingcapitulumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated same minutes counts idempotent`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(60))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(60))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `set minutes before rings is rejected`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetMinutes(60))
        assertEquals(ReadingcapitulumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcapitulumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears spec but keeps accumulated stats`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.Reset)
        assertEquals(ReadingcapitulumStage.Empty, h.stage)
        assertEquals(1, h.state.spec.seatRings)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ReadingcapitulumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `deadlock state survives later rings event readback`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(200))
        h.dispatch(ReadingcapitulumEvent.SetRings(4))
        assertEquals(true, h.state.deadlock)
    }

    @Test
    fun `clamped upper minutes still counts deadlock`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(300))
        assertEquals(240, h.state.spec.sessionMinutes)
        assertEquals(true, h.state.deadlock)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.deadlockCount)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(60))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(60))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `deadlock clears when minutes shorten`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(200))
        assertEquals(true, h.state.deadlock)
        h.dispatch(ReadingcapitulumEvent.SetMinutes(60))
        assertEquals(false, h.state.deadlock)
        assertEquals(1, h.stats.deadlockCount)
        assertEquals(ReadingcapitulumStage.Degraded, h.stage)
    }

    @Test
    fun `later rings event keeps deadlock count without double count`() {
        val h = ReadingcapitulumHost()
        h.dispatch(ReadingcapitulumEvent.SetRings(3))
        h.dispatch(ReadingcapitulumEvent.SetMinutes(200))
        h.dispatch(ReadingcapitulumEvent.SetRings(4))
        assertTrue(h.state.deadlock)
        assertEquals(1, h.stats.deadlockCount)
    }
}
