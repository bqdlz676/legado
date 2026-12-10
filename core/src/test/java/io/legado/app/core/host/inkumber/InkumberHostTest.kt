package io.legado.app.core.host.inkumber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 赭土状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkumberHostTest {

    @Test
    fun `fresh host starts empty with zero warm brown and no ashen`() {
        val h = InkumberHost()
        assertEquals(InkumberStage.Empty, h.stage)
        assertEquals(0f, h.state.warmBrown, 1e-4f)
        assertFalse(h.state.ashen)
        assertEquals(0f, h.state.spec.ironRatio, 1e-4f)
        assertEquals(100, h.state.spec.calcineTempC)
    }

    @Test
    fun `set iron seeds condition and lands ready`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0.5f))
        assertEquals(InkumberStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.ironRatio, 1e-4f)
    }

    @Test
    fun `standard iron and temp compute warm brown without ashen`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0.5f))
        h.dispatch(InkumberEvent.SetTemp(400))
        // 0.5×0.65 + (700-400)/600×0.35 = 0.325 + 0.175 = 0.5，400℃ 不判发灰。
        assertEquals(0.5f, h.state.warmBrown, 1e-3f)
        assertFalse(h.state.ashen)
        assertEquals(InkumberStage.Ready, h.stage)
    }

    @Test
    fun `iron below zero clamps to zero and above one clamps to one`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(-0.2f))
        assertEquals(0f, h.state.spec.ironRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkumberEvent.SetIron(1.5f))
        assertEquals(1f, h.state.spec.ironRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `temp below hundred clamps to hundred and above seven hundred clamps to seven hundred`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0.5f))
        h.dispatch(InkumberEvent.SetTemp(50))
        assertEquals(100, h.state.spec.calcineTempC)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkumberEvent.SetTemp(800))
        assertEquals(700, h.state.spec.calcineTempC)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high temp marks ashen and degrades`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0.5f))
        h.dispatch(InkumberEvent.SetTemp(600))
        assertTrue(h.state.ashen)
        assertEquals(1, h.stats.ashenCount)
        assertEquals(InkumberMark.ASHEN, h.lastMark)
        assertEquals(InkumberStage.Degraded, h.stage)
    }

    @Test
    fun `temp exactly five fifty does not ashen`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0.5f))
        h.dispatch(InkumberEvent.SetTemp(550))
        // 严格大于 550 才判发灰，临界值 550 不判。
        assertFalse(h.state.ashen)
    }

    @Test
    fun `temp five fifty one ashen`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0.5f))
        h.dispatch(InkumberEvent.SetTemp(551))
        assertTrue(h.state.ashen)
    }

    @Test
    fun `iron event reads back ashen without double counting`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0.5f))
        h.dispatch(InkumberEvent.SetTemp(600))
        h.dispatch(InkumberEvent.SetIron(0.6f))
        assertTrue(h.state.ashen)
        assertEquals(1, h.stats.ashenCount)
        assertEquals(InkumberMark.PLAIN, h.lastMark)
    }

    @Test
    fun `warm brown reaches one at full iron and lowest temp`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(1f))
        h.dispatch(InkumberEvent.SetTemp(100))
        assertEquals(1f, h.state.warmBrown, 1e-4f)
        assertTrue(h.state.warmBrown <= 1f)
    }

    @Test
    fun `warm brown stays within zero to one at bare extremes`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0f))
        h.dispatch(InkumberEvent.SetTemp(700))
        assertEquals(0f, h.state.warmBrown, 1e-4f)
        assertTrue(h.state.warmBrown >= 0f)
    }

    @Test
    fun `repeating same iron and temp is idempotent`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0.5f))
        h.dispatch(InkumberEvent.SetTemp(400))
        h.dispatch(InkumberEvent.SetIron(0.5f))
        h.dispatch(InkumberEvent.SetTemp(400))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkumberMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.warmBrown, 1e-3f)
    }

    @Test
    fun `set temp before iron is rejected and stays empty`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetTemp(400))
        assertEquals(InkumberStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkumberMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan iron enters failed and later events are rejected`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(Float.NaN))
        assertEquals(InkumberStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkumberEvent.SetTemp(400))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkumberMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite iron enters failed`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(Float.POSITIVE_INFINITY))
        assertEquals(InkumberStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0.5f))
        h.dispatch(InkumberEvent.SetTemp(400))
        h.dispatch(InkumberEvent.Reset)
        assertEquals(InkumberStage.Empty, h.stage)
        assertEquals(0f, h.state.warmBrown, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(-0.2f))
        h.dispatch(InkumberEvent.SetIron(0.5f))
        assertEquals(InkumberStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.ironRatio, 1e-4f)
    }

    @Test
    fun `clamped high temp still reads ashen`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(0.5f))
        // 原始 800 夹回上限 700，700 > 550 仍判发灰；钳制与发灰两条判定独立。
        h.dispatch(InkumberEvent.SetTemp(800))
        assertEquals(700, h.state.spec.calcineTempC)
        assertTrue(h.state.ashen)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(-0.2f))
        h.dispatch(InkumberEvent.SetIron(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkumberStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names iron field`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(Float.NaN))
        assertTrue(h.reason!!.contains("铁比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkumberHost()
        h.dispatch(InkumberEvent.SetIron(Float.POSITIVE_INFINITY))
        h.dispatch(InkumberEvent.Reset)
        assertEquals(InkumberStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkumberMark.PLAIN, h.lastMark)
    }
}
