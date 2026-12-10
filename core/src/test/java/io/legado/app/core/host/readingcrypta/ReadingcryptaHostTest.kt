package io.legado.app.core.host.readingcrypta

import io.legado.app.core.host.readingcrypta.ReadingcryptaEvent
import io.legado.app.core.host.readingcrypta.ReadingcryptaHost
import io.legado.app.core.host.readingcrypta.ReadingcryptaMark
import io.legado.app.core.host.readingcrypta.ReadingcryptaStage
import io.legado.app.core.host.readingcrypta.ReadingcryptaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读地窖状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcryptaHostTest {

    @Test
    fun `fresh host is empty with zero seclusion`() {
        val h = ReadingcryptaHost()
        assertEquals(ReadingcryptaStage.Empty, h.stage)
        assertEquals(0f, h.state.seclusion, 1e-6f)
        assertFalse(h.state.seepage)
    }

    @Test
    fun `set span lands ready with stored span`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        assertEquals(ReadingcryptaStage.Ready, h.stage)
        assertEquals(4000, h.state.spec.vaultSpanMm)
    }

    @Test
    fun `pitch before span is rejected`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetPitch(3400))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcryptaMark.REJECTED, h.lastMark)
        assertEquals(ReadingcryptaStage.Empty, h.stage)
    }

    @Test
    fun `span below lower bound clamps to twelve hundred`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(600))
        assertEquals(1200, h.state.spec.vaultSpanMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcryptaMark.CLAMPED, h.lastMark)
        assertEquals(ReadingcryptaStage.Degraded, h.stage)
    }

    @Test
    fun `span above upper bound clamps to eight thousand`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(9000))
        assertEquals(8000, h.state.spec.vaultSpanMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `pitch below lower bound clamps to eight hundred`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        h.dispatch(ReadingcryptaEvent.SetPitch(500))
        assertEquals(800, h.state.spec.columnPitchMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcryptaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `pitch above upper bound clamps to six thousand`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        h.dispatch(ReadingcryptaEvent.SetPitch(7000))
        assertEquals(6000, h.state.spec.columnPitchMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `pitch above five thousand flags seepage`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        h.dispatch(ReadingcryptaEvent.SetPitch(5001))
        assertTrue(h.state.seepage)
        assertEquals(1, h.stats.seepageCount)
        assertEquals(ReadingcryptaMark.SEEPAGE, h.lastMark)
        assertEquals(ReadingcryptaStage.Degraded, h.stage)
    }

    @Test
    fun `pitch at five thousand does not seep`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        h.dispatch(ReadingcryptaEvent.SetPitch(5000))
        assertFalse(h.state.seepage)
        assertEquals(0, h.stats.seepageCount)
        assertEquals(ReadingcryptaStage.Ready, h.stage)
    }

    @Test
    fun `seclusion formula matches manual value`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        h.dispatch(ReadingcryptaEvent.SetPitch(3400))
        assertEquals(0.5f, h.state.seclusion, 1e-6f)
        assertFalse(h.state.seepage)
    }

    @Test
    fun `same span and pitch repeated is idempotent`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        h.dispatch(ReadingcryptaEvent.SetPitch(3400))
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingcryptaMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        h.dispatch(ReadingcryptaEvent.SetPitch(3400))
        h.dispatch(ReadingcryptaEvent.Reset)
        assertEquals(ReadingcryptaStage.Empty, h.stage)
        assertEquals(1200, h.state.spec.vaultSpanMm)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `full range input saturates seclusion to one`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(8000))
        h.dispatch(ReadingcryptaEvent.SetPitch(800))
        assertEquals(1f, h.state.seclusion, 1e-6f)
    }

    @Test
    fun `minimum input yields zero point zero seven five`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(1200))
        h.dispatch(ReadingcryptaEvent.SetPitch(6000))
        assertEquals(0.075f, h.state.seclusion, 1e-6f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ReadingcryptaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed count stays zero on normal flow`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        h.dispatch(ReadingcryptaEvent.SetPitch(3400))
        h.dispatch(ReadingcryptaEvent.SetSpan(1200))
        assertEquals(0, h.stats.failedCount)
        assertEquals(ReadingcryptaStage.Ready, h.stage)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(4000))
        h.dispatch(ReadingcryptaEvent.SetPitch(3400))
        assertEquals(2, h.stats.eventTotal)
    }

    // 边界：只设拱跨、柱距未设取下限 800，幽深度 = 8000/8000×0.5 + (6000−800)/5200×0.5 = 1.0，不渗水。
    @Test
    fun `span only blends pitch lower bound part`() {
        val h = ReadingcryptaHost()
        h.dispatch(ReadingcryptaEvent.SetSpan(8000))
        assertEquals(1f, h.state.seclusion, 1e-6f)
        assertFalse(h.state.seepage)
    }
}
