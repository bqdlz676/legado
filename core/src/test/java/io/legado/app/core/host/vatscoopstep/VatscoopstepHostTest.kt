package io.legado.app.core.host.vatscoopstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 捣浆分阶纯 JVM 单测：逐条对照派单判据，边界值归属固定归高阶，断言均为具体值。
 */
class VatscoopstepHostTest {

    private fun host() = VatscoopstepHost()

    private fun inspect(h: VatscoopstepHost, degree: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(degree = degree, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `zero degree lands raw`() {
        val h = host()
        inspect(h, 0)
        assertTrue(h.state.resolved)
        assertEquals(BeatStage.RAW, h.state.stage)
        assertEquals("生料", h.state.stageLabel)
        assertEquals(0, h.state.lowerBound)
        assertEquals(10, h.state.upperBound)
        assertEquals("vatscoopstep-raw", h.state.messageKey)
        assertEquals("vatscoopstep-advice-coarse", h.state.adviceKey)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `nine stays raw`() {
        val h = host()
        inspect(h, 9)
        assertEquals(BeatStage.RAW, h.state.stage)
        assertEquals(0, h.state.lowerBound)
        assertEquals(10, h.state.upperBound)
    }

    @Test
    fun `boundary ten belongs to coarse higher stage`() {
        val h = host()
        inspect(h, 10)
        assertEquals(BeatStage.COARSE, h.state.stage)
        assertEquals("粗捣", h.state.stageLabel)
        assertEquals(10, h.state.lowerBound)
        assertEquals(25, h.state.upperBound)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `boundary twenty five belongs to medium`() {
        val h = host()
        inspect(h, 25)
        assertEquals(BeatStage.MEDIUM, h.state.stage)
        assertEquals("中捣", h.state.stageLabel)
        assertEquals(25, h.state.lowerBound)
        assertEquals(40, h.state.upperBound)
    }

    @Test
    fun `boundary forty belongs to fine`() {
        val h = host()
        inspect(h, 40)
        assertEquals(BeatStage.FINE, h.state.stage)
        assertEquals("细捣", h.state.stageLabel)
        assertEquals(40, h.state.lowerBound)
        assertEquals(55, h.state.upperBound)
    }

    @Test
    fun `boundary fifty five belongs to pulped`() {
        val h = host()
        inspect(h, 55)
        assertEquals(BeatStage.PULPED, h.state.stage)
        assertEquals("烂浆", h.state.stageLabel)
        assertEquals(55, h.state.lowerBound)
        assertEquals(100, h.state.upperBound)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `seventeen lands coarse`() {
        val h = host()
        inspect(h, 17)
        assertEquals(BeatStage.COARSE, h.state.stage)
        assertEquals(10, h.state.lowerBound)
        assertEquals(25, h.state.upperBound)
        assertEquals("转中捣", h.state.nextAdvice)
    }

    @Test
    fun `thirty lands medium`() {
        val h = host()
        inspect(h, 30)
        assertEquals(BeatStage.MEDIUM, h.state.stage)
        assertEquals(25, h.state.lowerBound)
        assertEquals(40, h.state.upperBound)
    }

    @Test
    fun `forty seven lands fine`() {
        val h = host()
        inspect(h, 47)
        assertEquals(BeatStage.FINE, h.state.stage)
        assertEquals(40, h.state.lowerBound)
        assertEquals(55, h.state.upperBound)
    }

    @Test
    fun `sixty lands pulped degraded`() {
        val h = host()
        inspect(h, 60)
        assertEquals(BeatStage.PULPED, h.state.stage)
        assertFalse(h.state.resolved)
        assertEquals("vatscoopstep-pulped", h.state.messageKey)
        assertEquals("vatscoopstep-advice-relax-beating", h.state.adviceKey)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(1, h.stats.pulpedCount)
    }

    @Test
    fun `degree one hundred stays pulped valid`() {
        val h = host()
        inspect(h, 100)
        assertEquals(BeatStage.PULPED, h.state.stage)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `negative degree fails`() {
        val h = host()
        inspect(h, -1)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("vatscoopstep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `over one hundred reports out of range`() {
        val h = host()
        inspect(h, 101)
        assertEquals(StepMark.OUT_OF_RANGE, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals("vatscoopstep-out-of-range", h.lastHint)
        assertEquals(1, h.stats.outOfRangeCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 30)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `stage counts accumulate across bands`() {
        val h = host()
        inspect(h, 0)
        inspect(h, 17)
        inspect(h, 30)
        inspect(h, 47)
        inspect(h, 60)
        assertEquals(1, h.stats.rawCount)
        assertEquals(1, h.stats.coarseCount)
        assertEquals(1, h.stats.mediumCount)
        assertEquals(1, h.stats.fineCount)
        assertEquals(1, h.stats.pulpedCount)
        assertEquals(4, h.stats.readyCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(5, h.stats.eventTotal)
    }

    @Test
    fun `same degree yields same band idempotently`() {
        val first = host()
        inspect(first, 30)
        val second = host()
        inspect(second, 30)
        assertEquals(first.state.stage, second.state.stage)
        assertEquals(first.state.lowerBound, second.state.lowerBound)
        assertEquals(first.state.upperBound, second.state.upperBound)
    }

    @Test
    fun `boundary table exposes five bands in order`() {
        val h = host()
        val table = h.boundaries()
        assertEquals(5, table.size)
        assertEquals(BeatStage.RAW, table[0].stage)
        assertEquals(BeatStage.PULPED, table[4].stage)
        assertEquals(10, table[1].lower)
        assertEquals(55, table[3].upper)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 30)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["mediumCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["outOfRangeCount"])
        assertEquals(0, snap["degradedCount"])
    }

    @Test
    fun `failed host recovers on later valid inspect`() {
        val h = host()
        inspect(h, -1)
        inspect(h, 30)
        assertEquals(StepStage.Ready, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `reset retains invalid outOfRange counters`() {
        val h = host()
        inspect(h, -1)
        inspect(h, 101)
        h.dispatch(StepEvent.Reset)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.outOfRangeCount)
        // eventTotal 每条 dispatch +1（主件 44），两条 Inspect + 一条 Reset 共 3。
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `mixed batch tally matches inspects`() {
        val h = host()
        inspect(h, -1)
        inspect(h, 101)
        inspect(h, 0)
        inspect(h, 60)
        assertEquals(4, h.stats.eventTotal)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.outOfRangeCount)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `fresh host snapshot baseline all zero`() {
        val h = host()
        assertTrue(h.stats.snapshot().values.all { it == 0 })
    }
}
