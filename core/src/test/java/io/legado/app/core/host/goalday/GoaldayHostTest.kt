package io.legado.app.core.host.goalday

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** goalday 当日目标纯 JVM 单测；整数口径，断言均为具体值。 */
class GoaldayHostTest {

    private fun hostWith(
        readWords: Int,
        readMinutes: Int,
        goalWords: Int,
        goalMinutes: Int,
    ): GoaldayHost {
        val host = GoaldayHost()
        host.accept(DayEvent.DataReady(DayInput(readWords, readMinutes, goalWords, goalMinutes)))
        return host
    }

    @Test
    fun `half goal words gives five hundred per mille and remaining gap`() {
        val host = hostWith(2500, 10, 5000, 30)
        val result = host.accept(DayEvent.Compile(nowMs = 1796633663000L))
        assertEquals(DayMark.Ok, result.mark)
        assertEquals(DayStage.Ready, host.stage())
        assertEquals(500, result.state.ratePerMille)
        assertFalse(result.state.met)
        assertEquals(2500, result.state.remainingWords)
        assertEquals(20, result.state.remainingMinutes)
    }

    @Test
    fun `exact goal words reaches one thousand per mille and met`() {
        val host = hostWith(5000, 30, 5000, 30)
        val state = host.accept(DayEvent.Compile(nowMs = 0L)).state
        assertEquals(1000, state.ratePerMille)
        assertTrue(state.met)
        assertEquals(0, state.remainingWords)
        assertEquals(0, state.remainingMinutes)
    }

    @Test
    fun `triple goal clamps rate to two thousand and degrade`() {
        val host = hostWith(15000, 30, 5000, 30)
        val result = host.accept(DayEvent.Compile(nowMs = 0L))
        assertEquals(DayMark.Degraded, result.mark)
        assertEquals(DayStage.Degraded, host.stage())
        assertEquals(2000, result.state.ratePerMille)
        assertTrue(result.state.met)
        assertEquals(0, result.state.remainingWords)
    }

    @Test
    fun `zero both goals enters empty source`() {
        val host = hostWith(1200, 8, 0, 0)
        val result = host.accept(DayEvent.Compile(nowMs = 0L))
        assertEquals(DayMark.EmptySource, result.mark)
        assertEquals(DayStage.Empty, host.stage())
        assertEquals(0, result.state.ratePerMille)
        assertFalse(result.state.met)
    }

    @Test
    fun `negative read words fails invalid`() {
        val host = hostWith(-1, 8, 5000, 30)
        val result = host.accept(DayEvent.Compile(nowMs = 0L))
        assertEquals(DayMark.Invalid, result.mark)
        assertEquals(DayStage.Failed, host.stage())
        assertEquals(0, result.state.ratePerMille)
        assertEquals(0, result.state.remainingWords)
    }

    @Test
    fun `negative goal minutes fails invalid`() {
        val host = hostWith(1200, 8, 5000, -30)
        val result = host.accept(DayEvent.Compile(nowMs = 0L))
        assertEquals(DayMark.Invalid, result.mark)
        assertEquals(DayStage.Failed, host.stage())
    }

    @Test
    fun `words goal absent falls back to minutes ratio`() {
        val host = hostWith(0, 15, 0, 30)
        val state = host.accept(DayEvent.Compile(nowMs = 0L)).state
        assertEquals(500, state.ratePerMille)
        assertFalse(state.met)
        assertEquals(15, state.remainingMinutes)
    }

    @Test
    fun `minutes exact goal met when words goal absent`() {
        val host = hostWith(0, 30, 0, 30)
        val state = host.accept(DayEvent.Compile(nowMs = 0L)).state
        assertEquals(1000, state.ratePerMille)
        assertTrue(state.met)
        assertEquals(0, state.remainingMinutes)
    }

    @Test
    fun `reset clears snapshot back to empty zero`() {
        val host = hostWith(2500, 10, 5000, 30)
        host.accept(DayEvent.Compile(nowMs = 0L))
        host.accept(DayEvent.Reset)
        assertEquals(DayStage.Empty, host.stage())
        assertEquals(0, host.snapshot().ratePerMille)
        assertEquals(0, host.snapshot().remainingWords)
        assertFalse(host.snapshot().met)
    }

    @Test
    fun `stats bucket records met invalid and peak rate`() {
        val host = hostWith(2500, 10, 5000, 30)
        host.accept(DayEvent.Compile(nowMs = 0L))
        host.accept(DayEvent.DataReady(DayInput(5000, 30, 5000, 30)))
        host.accept(DayEvent.Compile(nowMs = 0L))
        val s = host.stats().snapshot()
        assertEquals(4, s["events"])
        assertEquals(1, s["met"])
        assertEquals(0, s["invalid"])
        assertEquals(1000, s["peakRate"])
    }

    @Test
    fun `snapshot copy stays immutable after re ready`() {
        val host = hostWith(2500, 10, 5000, 30)
        host.accept(DayEvent.Compile(nowMs = 0L))
        val snap = host.snapshot()
        host.accept(DayEvent.DataReady(DayInput(5000, 30, 5000, 30)))
        host.accept(DayEvent.Compile(nowMs = 0L))
        assertEquals(500, snap.ratePerMille)
        assertEquals(1000, host.snapshot().ratePerMille)
    }

    @Test
    fun `minutes over does not meet words basis when words goal positive`() {
        val host = hostWith(2000, 60, 5000, 30)
        val state = host.accept(DayEvent.Compile(nowMs = 0L)).state
        assertFalse(state.met)
        assertEquals(3000, state.remainingWords)
        assertEquals(0, state.remainingMinutes)
    }

    @Test
    fun `fresh host before data ready is empty`() {
        val host = GoaldayHost()
        assertEquals(DayStage.Empty, host.stage())
        assertEquals(0, host.snapshot().ratePerMille)
        assertFalse(host.snapshot().met)
    }

    @Test
    fun `over read beyond goal leaves remaining words zero`() {
        val host = hostWith(6000, 30, 5000, 30)
        val state = host.accept(DayEvent.Compile(nowMs = 0L)).state
        assertEquals(1200, state.ratePerMille)
        assertTrue(state.met)
        assertEquals(0, state.remainingWords)
    }

    @Test
    fun `翻倍完成率恰两千不触发钳制`() {
        val host = hostWith(10000, 30, 5000, 30)
        val result = host.accept(DayEvent.Compile(nowMs = 0L))
        assertEquals(DayMark.Ok, result.mark)
        assertEquals(DayStage.Ready, host.stage())
        assertEquals(2000, result.state.ratePerMille)
        assertTrue(result.state.met)
    }

    @Test
    fun `分钟口径越界同样钳到两千`() {
        val host = hostWith(0, 90, 0, 30)
        val result = host.accept(DayEvent.Compile(nowMs = 0L))
        assertEquals(DayMark.Degraded, result.mark)
        assertEquals(2000, result.state.ratePerMille)
        assertTrue(result.state.met)
    }
}
