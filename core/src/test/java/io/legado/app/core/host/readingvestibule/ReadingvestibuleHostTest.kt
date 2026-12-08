package io.legado.app.core.host.readingvestibule

import io.legado.app.core.host.readingvestibule.ReadingvestibuleEvent
import io.legado.app.core.host.readingvestibule.ReadingvestibuleHost
import io.legado.app.core.host.readingvestibule.ReadingvestibuleMark
import io.legado.app.core.host.readingvestibule.ReadingvestibuleStage
import io.legado.app.core.host.readingvestibule.ReadingvestibuleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读门厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingvestibuleHostTest {

    @Test
    fun `fresh host starts empty with zero transition and not stagnant`() {
        val h = ReadingvestibuleHost()
        assertEquals(ReadingvestibuleStage.Empty, h.stage)
        assertEquals(0f, h.state.transition, 1e-4f)
        assertFalse(h.state.stagnant)
    }

    @Test
    fun `set depth seeds condition and lands ready`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(1500f))
        assertEquals(ReadingvestibuleStage.Ready, h.stage)
        assertEquals(0.5f, h.state.transition, 1e-4f)
        assertFalse(h.state.stagnant)
    }

    @Test
    fun `depth below three hundred clamps to three hundred and counts clamped`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(120f))
        assertEquals(300f, h.state.spec.depthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingvestibuleMark.CLAMPED, h.lastMark)
        assertEquals(ReadingvestibuleStage.Degraded, h.stage)
    }

    @Test
    fun `depth above fifteen hundred clamps to fifteen hundred`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(2200f))
        assertEquals(1500f, h.state.spec.depthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `air change above twelve clamps to twelve`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(900f))
        h.dispatch(ReadingvestibuleEvent.SetAirChange(15f))
        assertEquals(12f, h.state.spec.airChangePerHour, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative air change clamps to zero and counts clamped`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(900f))
        h.dispatch(ReadingvestibuleEvent.SetAirChange(-1f))
        assertEquals(0f, h.state.spec.airChangePerHour, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingvestibuleMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `shallow depth on still air keeps low transition and goes stagnant`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(300f))
        h.dispatch(ReadingvestibuleEvent.SetAirChange(0f))
        assertTrue(h.state.stagnant)
        assertEquals(0.1f, h.state.transition, 1e-3f)
        assertEquals(1, h.stats.stagnantCount)
        assertEquals(ReadingvestibuleMark.STAGNANT, h.lastMark)
        assertEquals(ReadingvestibuleStage.Degraded, h.stage)
    }

    @Test
    fun `depth reseat after stagnant does not double count stagnant`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(300f))
        h.dispatch(ReadingvestibuleEvent.SetAirChange(0f))
        assertEquals(1, h.stats.stagnantCount)
        // 进深重设：闷滞持续，计数不再增加。
        h.dispatch(ReadingvestibuleEvent.SetDepth(320f))
        assertEquals(1, h.stats.stagnantCount)
        assertTrue(h.state.stagnant)
    }

    @Test
    fun `air change exactly two does not stagnate`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(900f))
        // 2 恰等于阈值，严格小于才闷滞。
        h.dispatch(ReadingvestibuleEvent.SetAirChange(2f))
        assertFalse(h.state.stagnant)
    }

    @Test
    fun `air change below two stagnates`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(900f))
        h.dispatch(ReadingvestibuleEvent.SetAirChange(1.9f))
        assertTrue(h.state.stagnant)
    }

    @Test
    fun `depth alone does not flag stagnant before air is set`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(300f))
        // 换气次数未设前，默认 0 不得触发闷滞标志（airKnown 守卫）。
        assertFalse(h.state.stagnant)
    }

    @Test
    fun `repeating same depth and air change is idempotent`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(900f))
        h.dispatch(ReadingvestibuleEvent.SetAirChange(6f))
        h.dispatch(ReadingvestibuleEvent.SetAirChange(6f))
        h.dispatch(ReadingvestibuleEvent.SetDepth(900f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingvestibuleMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `set air change before depth is rejected and stays empty`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetAirChange(6f))
        assertEquals(ReadingvestibuleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingvestibuleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth enters failed and later events are rejected`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(Float.NaN))
        assertEquals(ReadingvestibuleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingvestibuleEvent.SetAirChange(6f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingvestibuleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite air change enters failed`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(900f))
        h.dispatch(ReadingvestibuleEvent.SetAirChange(Float.POSITIVE_INFINITY))
        assertEquals(ReadingvestibuleStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(900f))
        h.dispatch(ReadingvestibuleEvent.SetAirChange(6f))
        h.dispatch(ReadingvestibuleEvent.Reset)
        assertEquals(ReadingvestibuleStage.Empty, h.stage)
        assertEquals(0f, h.state.transition, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingvestibuleHost()
        h.dispatch(ReadingvestibuleEvent.SetDepth(2200f))
        h.dispatch(ReadingvestibuleEvent.SetDepth(2200f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 换气尚未设过，幂等要求 rawAir 同值不成立；两次 2200 均越 1500 上限，各钳制计一次。
        assertEquals(2, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingvestibuleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
