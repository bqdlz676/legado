package io.legado.app.core.host.inkdragonblood

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 龙血竭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkdragonbloodHostTest {

    @Test
    fun `fresh host starts empty with zero crimson and no scarred`() {
        val h = InkdragonbloodHost()
        assertEquals(InkdragonbloodStage.Empty, h.stage)
        assertEquals(0f, h.state.crimson, 1e-4f)
        assertFalse(h.state.scarred)
        assertEquals(0f, h.state.spec.resinPurity, 1e-4f)
        assertEquals(10, h.state.spec.millTempC)
    }

    @Test
    fun `set purity seeds condition and lands ready`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        assertEquals(InkdragonbloodStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.resinPurity, 1e-4f)
    }

    @Test
    fun `standard purity and temp compute crimson without scarred`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        h.dispatch(InkdragonbloodEvent.SetTemp(45))
        // 0.5×0.75 + (80-45)/70×0.25 = 0.375 + 0.125 = 0.5，45℃ 不判结疤。
        assertEquals(0.5f, h.state.crimson, 1e-3f)
        assertFalse(h.state.scarred)
        assertEquals(InkdragonbloodStage.Ready, h.stage)
    }

    @Test
    fun `purity below zero clamps to zero and above one clamps to one`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(-0.2f))
        assertEquals(0f, h.state.spec.resinPurity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkdragonbloodEvent.SetPurity(1.5f))
        assertEquals(1f, h.state.spec.resinPurity, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `temp below ten clamps to ten and above eighty clamps to eighty`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        h.dispatch(InkdragonbloodEvent.SetTemp(5))
        assertEquals(10, h.state.spec.millTempC)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkdragonbloodEvent.SetTemp(90))
        assertEquals(80, h.state.spec.millTempC)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high temp marks scarred and degrades`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        h.dispatch(InkdragonbloodEvent.SetTemp(75))
        assertTrue(h.state.scarred)
        assertEquals(1, h.stats.scarredCount)
        assertEquals(InkdragonbloodMark.SCARRED, h.lastMark)
        assertEquals(InkdragonbloodStage.Degraded, h.stage)
    }

    @Test
    fun `temp exactly seventy does not scarred`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        h.dispatch(InkdragonbloodEvent.SetTemp(70))
        // 严格大于 70 才判结疤，临界值 70 不判。
        assertFalse(h.state.scarred)
    }

    @Test
    fun `temp seventy one scarred`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        h.dispatch(InkdragonbloodEvent.SetTemp(71))
        assertTrue(h.state.scarred)
    }

    @Test
    fun `purity event reads back scarred without double counting`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        h.dispatch(InkdragonbloodEvent.SetTemp(75))
        h.dispatch(InkdragonbloodEvent.SetPurity(0.6f))
        assertTrue(h.state.scarred)
        assertEquals(1, h.stats.scarredCount)
        assertEquals(InkdragonbloodMark.PLAIN, h.lastMark)
    }

    @Test
    fun `crimson reaches one at full purity and lowest temp`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(1f))
        h.dispatch(InkdragonbloodEvent.SetTemp(10))
        assertEquals(1f, h.state.crimson, 1e-4f)
        assertTrue(h.state.crimson <= 1f)
    }

    @Test
    fun `crimson stays zero at bare purity and highest temp`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0f))
        h.dispatch(InkdragonbloodEvent.SetTemp(80))
        assertEquals(0f, h.state.crimson, 1e-4f)
        assertTrue(h.state.crimson >= 0f)
    }

    @Test
    fun `repeating same purity and temp is idempotent`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        h.dispatch(InkdragonbloodEvent.SetTemp(45))
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        h.dispatch(InkdragonbloodEvent.SetTemp(45))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkdragonbloodMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.crimson, 1e-3f)
    }

    @Test
    fun `set temp before purity is rejected and stays empty`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetTemp(45))
        assertEquals(InkdragonbloodStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkdragonbloodMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan purity enters failed and later events are rejected`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(Float.NaN))
        assertEquals(InkdragonbloodStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkdragonbloodEvent.SetTemp(45))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkdragonbloodMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite purity enters failed`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(Float.POSITIVE_INFINITY))
        assertEquals(InkdragonbloodStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        h.dispatch(InkdragonbloodEvent.SetTemp(45))
        h.dispatch(InkdragonbloodEvent.Reset)
        assertEquals(InkdragonbloodStage.Empty, h.stage)
        assertEquals(0f, h.state.crimson, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(-0.2f))
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        assertEquals(InkdragonbloodStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.resinPurity, 1e-4f)
    }

    @Test
    fun `clamped high temp still reads scarred`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(0.5f))
        // 原始 90 夹回上限 80，80 > 70 仍判结疤；钳制与结疤两条判定独立。
        h.dispatch(InkdragonbloodEvent.SetTemp(90))
        assertEquals(80, h.state.spec.millTempC)
        assertTrue(h.state.scarred)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(-0.2f))
        h.dispatch(InkdragonbloodEvent.SetPurity(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkdragonbloodStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names purity field`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(Float.NaN))
        assertTrue(h.reason!!.contains("纯度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkdragonbloodHost()
        h.dispatch(InkdragonbloodEvent.SetPurity(Float.POSITIVE_INFINITY))
        h.dispatch(InkdragonbloodEvent.Reset)
        assertEquals(InkdragonbloodStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkdragonbloodMark.PLAIN, h.lastMark)
    }
}
