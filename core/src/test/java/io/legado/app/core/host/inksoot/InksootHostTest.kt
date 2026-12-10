package io.legado.app.core.host.inksoot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 松烟墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InksootHostTest {

    @Test
    fun `fresh host starts empty with zero blackness and no ashed`() {
        val h = InksootHost()
        assertEquals(InksootStage.Empty, h.stage)
        assertEquals(0f, h.state.blackness, 1e-4f)
        assertFalse(h.state.ashed)
    }

    @Test
    fun `set lampblack seeds condition and lands ready`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(0.5f))
        assertEquals(InksootStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.lampblackRatio, 1e-4f)
    }

    @Test
    fun `standard ratio and pounds compute half blackness without ashed`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(0.5f))
        h.dispatch(InksootEvent.SetPounds(150))
        // 0.5×0.7 + 150/300×0.3 = 0.35 + 0.15 = 0.5，不判发灰。
        assertEquals(0.5f, h.state.blackness, 1e-4f)
        assertFalse(h.state.ashed)
        assertEquals(InksootStage.Ready, h.stage)
    }

    @Test
    fun `ratio below zero clamps to zero and above one clamps to one`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(-0.2f))
        assertEquals(0f, h.state.spec.lampblackRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InksootEvent.SetLampblack(1.5f))
        assertEquals(1f, h.state.spec.lampblackRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `pounds below zero clamps to zero and above three hundred clamps to three hundred`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(0.5f))
        h.dispatch(InksootEvent.SetPounds(-5))
        assertEquals(0, h.state.spec.poundCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InksootEvent.SetPounds(350))
        assertEquals(300, h.state.spec.poundCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `short pounding marks ashed and degrades`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(0.5f))
        h.dispatch(InksootEvent.SetPounds(20))
        assertTrue(h.state.ashed)
        assertEquals(1, h.stats.ashedCount)
        assertEquals(InksootMark.ASHED, h.lastMark)
        assertEquals(InksootStage.Degraded, h.stage)
    }

    @Test
    fun `pounds exactly thirty does not ash`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(0.5f))
        h.dispatch(InksootEvent.SetPounds(30))
        // 严格小于 30 才判发灰，临界值 30 不判。
        assertFalse(h.state.ashed)
    }

    @Test
    fun `lampblack event reads back ashed without double counting`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(0.5f))
        h.dispatch(InksootEvent.SetPounds(20))
        h.dispatch(InksootEvent.SetLampblack(0.6f))
        assertTrue(h.state.ashed)
        assertEquals(1, h.stats.ashedCount)
        assertEquals(InksootMark.PLAIN, h.lastMark)
    }

    @Test
    fun `blackness never exceeds one even at full ratio and pounds`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(1f))
        h.dispatch(InksootEvent.SetPounds(300))
        assertEquals(1f, h.state.blackness, 1e-4f)
        assertTrue(h.state.blackness <= 1f)
    }

    @Test
    fun `blackness stays within zero to one at worst end`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(0f))
        h.dispatch(InksootEvent.SetPounds(0))
        assertEquals(0f, h.state.blackness, 1e-4f)
        assertTrue(h.state.blackness >= 0f)
    }

    @Test
    fun `repeating same ratio and pounds is idempotent`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(0.5f))
        h.dispatch(InksootEvent.SetPounds(150))
        h.dispatch(InksootEvent.SetLampblack(0.5f))
        h.dispatch(InksootEvent.SetPounds(150))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InksootMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.blackness, 1e-4f)
    }

    @Test
    fun `set pounds before lampblack is rejected and stays empty`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetPounds(150))
        assertEquals(InksootStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksootMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan ratio enters failed and later events are rejected`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(Float.NaN))
        assertEquals(InksootStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InksootEvent.SetPounds(150))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksootMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite ratio enters failed`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(Float.POSITIVE_INFINITY))
        assertEquals(InksootStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(0.5f))
        h.dispatch(InksootEvent.SetPounds(150))
        h.dispatch(InksootEvent.Reset)
        assertEquals(InksootStage.Empty, h.stage)
        assertEquals(0f, h.state.blackness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(-0.2f))
        h.dispatch(InksootEvent.SetLampblack(0.5f))
        assertEquals(InksootStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.lampblackRatio, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(-0.2f))
        h.dispatch(InksootEvent.SetLampblack(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InksootStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names ratio field`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(Float.NaN))
        assertTrue(h.reason!!.contains("烟料纯度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InksootHost()
        h.dispatch(InksootEvent.SetLampblack(Float.POSITIVE_INFINITY))
        h.dispatch(InksootEvent.Reset)
        assertEquals(InksootStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InksootMark.PLAIN, h.lastMark)
    }
}
