package io.legado.app.core.host.readingcalefactory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 取暖室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcalefactoryHostTest {

    @Test
    fun `fresh host starts empty with zero comfort and no stuffy`() {
        val h = ReadingcalefactoryHost()
        assertEquals(ReadingcalefactoryStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 1e-4f)
        assertFalse(h.state.stuffy)
        assertEquals(0, h.state.spec.hearthCount)
        assertEquals(5, h.state.spec.roomTempC)
    }

    @Test
    fun `set hearths seeds condition and lands ready`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        assertEquals(ReadingcalefactoryStage.Ready, h.stage)
        assertEquals(2, h.state.spec.hearthCount)
    }

    @Test
    fun `standard hearths and temp compute comfort without stuffy`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(22))
        // (1-0)×0.6 + (6-2)/6×0.4 = 0.6 + 0.2667 = 0.8667，不判燥热。
        assertEquals(0.8667f, h.state.comfort, 1e-3f)
        assertFalse(h.state.stuffy)
        assertEquals(ReadingcalefactoryStage.Ready, h.stage)
    }

    @Test
    fun `hearth below zero clamps to zero and above six clamps to six`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(-1))
        assertEquals(0, h.state.spec.hearthCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingcalefactoryEvent.SetHearths(9))
        assertEquals(6, h.state.spec.hearthCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `temp below five clamps to five and above forty clamps to forty`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(0))
        assertEquals(5, h.state.spec.roomTempC)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingcalefactoryEvent.SetTemp(45))
        assertEquals(40, h.state.spec.roomTempC)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `hot room marks stuffy and degrades`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(33))
        assertTrue(h.state.stuffy)
        assertEquals(1, h.stats.stuffyCount)
        assertEquals(ReadingcalefactoryMark.STUFFY, h.lastMark)
        assertEquals(ReadingcalefactoryStage.Degraded, h.stage)
    }

    @Test
    fun `temp exactly thirty two does not stuffy`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(32))
        // 严格大于 32 才判燥热，临界值 32 不判。
        assertFalse(h.state.stuffy)
    }

    @Test
    fun `temp thirty three stuffies`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(33))
        assertTrue(h.state.stuffy)
    }

    @Test
    fun `hearth event reads back stuffy without double counting`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(33))
        h.dispatch(ReadingcalefactoryEvent.SetHearths(3))
        assertTrue(h.state.stuffy)
        assertEquals(1, h.stats.stuffyCount)
        assertEquals(ReadingcalefactoryMark.PLAIN, h.lastMark)
    }

    @Test
    fun `comfort reaches one at zero hearths and twenty two temp`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(0))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(22))
        assertEquals(1f, h.state.comfort, 1e-4f)
        assertTrue(h.state.comfort <= 1f)
    }

    @Test
    fun `comfort stays nonnegative at hottest room and full hearths`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(6))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(40))
        assertEquals(0f, h.state.comfort, 1e-4f)
        assertTrue(h.state.comfort >= 0f)
    }

    @Test
    fun `repeating same hearths and temp is idempotent`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(22))
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(22))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcalefactoryMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.8667f, h.state.comfort, 1e-3f)
    }

    @Test
    fun `set temp before hearths is rejected and stays empty`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetTemp(22))
        assertEquals(ReadingcalefactoryStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcalefactoryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(22))
        h.dispatch(ReadingcalefactoryEvent.Reset)
        assertEquals(ReadingcalefactoryStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(-1))
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        assertEquals(ReadingcalefactoryStage.Degraded, h.stage)
        assertEquals(2, h.state.spec.hearthCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(-1))
        h.dispatch(ReadingcalefactoryEvent.SetHearths(-1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingcalefactoryStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(22))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(22))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `stuffy clears when temp cools`() {
        val h = ReadingcalefactoryHost()
        h.dispatch(ReadingcalefactoryEvent.SetHearths(2))
        h.dispatch(ReadingcalefactoryEvent.SetTemp(33))
        assertTrue(h.state.stuffy)
        h.dispatch(ReadingcalefactoryEvent.SetTemp(22))
        assertFalse(h.state.stuffy)
        assertEquals(1, h.stats.stuffyCount)
        assertEquals(0.8667f, h.state.comfort, 1e-3f)
        assertEquals(ReadingcalefactoryStage.Degraded, h.stage)
    }
}
