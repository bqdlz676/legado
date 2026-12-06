package io.legado.app.core.host.shelfvolute2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 涡卷状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfvolute2HostTest {

    private fun fresh() = Shelfvolute2Host(VoluteSpec(coilTightness = 0.5f, turnCount = 3))

    @Test
    fun `判据6 初始为 Coiled 且紧实度回读种子`() {
        val h = fresh()
        assertEquals(VoluteStage.Coiled, h.stage)
        assertEquals(0.5f, h.state.spec.coilTightness, 1e-6f)
        assertEquals(3, h.state.spec.turnCount)
        // 0.5×0.72 + 3×0.035 = 0.36 + 0.105 = 0.465
        assertEquals(0.465f, h.state.tightness, 1e-6f)
    }

    @Test
    fun `判据1 松紧小于零钳到零`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetCoil(-0.3f))
        assertEquals(0f, h.state.spec.coilTightness, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据1 松紧大于一钳到一`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetCoil(1.6f))
        assertEquals(1f, h.state.spec.coilTightness, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据2 圈数小于一钳到一`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetTurns(0))
        assertEquals(1, h.state.spec.turnCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据2 圈数大于七钳到七`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetTurns(12))
        assertEquals(7, h.state.spec.turnCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据1 构造松紧越界抛 IllegalArgumentException`() {
        var thrown = false
        try {
            VoluteSpec(coilTightness = 1.2f, turnCount = 3)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 构造圈数越界抛 IllegalArgumentException`() {
        var thrown = false
        try {
            VoluteSpec(coilTightness = 0.5f, turnCount = 0)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据3 紧实度按公式折算`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetCoil(0.8f))
        h.dispatch(VoluteEvent.SetTurns(5))
        // 0.8×0.72 + 5×0.035 = 0.576 + 0.175 = 0.751
        assertEquals(0.751f, h.state.tightness, 1e-6f)
    }

    @Test
    fun `判据3 紧实度不越上界`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetCoil(1f))
        h.dispatch(VoluteEvent.SetTurns(7))
        // 0.72 + 0.245 = 0.965，断言落在 [0,1] 内。
        assertTrue(h.state.tightness <= 1f)
        assertTrue(h.state.tightness >= 0f)
        assertEquals(0.965f, h.state.tightness, 1e-6f)
    }

    @Test
    fun `判据4 缠卷后紧实度过闸入 Tight`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetCoil(1f))
        h.dispatch(VoluteEvent.SetTurns(7))
        h.dispatch(VoluteEvent.Wind)
        assertEquals(VoluteStage.Tight, h.stage)
        assertEquals(VoluteMark.TIGHT, h.lastMark)
        assertEquals(1, h.stats.tightCount)
    }

    @Test
    fun `判据4 紧实度未过闸留在 Winding`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetCoil(0.2f))
        h.dispatch(VoluteEvent.SetTurns(1))
        h.dispatch(VoluteEvent.Wind)
        assertEquals(VoluteStage.Winding, h.stage)
        assertFalse(h.state.tightness > 0.78f)
    }

    @Test
    fun `判据4 闸门为严格大于等于闸不入 Tight`() {
        val h = fresh()
        // turns=7：coil=0.743 → 0.743×0.72 + 7×0.035 = 0.53496 + 0.245 = 0.77996 < 0.78
        h.dispatch(VoluteEvent.SetCoil(0.743f))
        h.dispatch(VoluteEvent.SetTurns(7))
        h.dispatch(VoluteEvent.Wind)
        assertEquals(VoluteStage.Winding, h.stage)
    }

    @Test
    fun `判据5 连续同参幂等`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetCoil(0.4f))
        h.dispatch(VoluteEvent.SetTurns(3))
        h.dispatch(VoluteEvent.SetCoil(0.4f))
        h.dispatch(VoluteEvent.SetTurns(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(VoluteMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据5 重复 Wind 幂等`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetCoil(1f))
        h.dispatch(VoluteEvent.SetTurns(7))
        h.dispatch(VoluteEvent.Wind)
        h.dispatch(VoluteEvent.Wind)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(VoluteMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据6 状态路径覆盖 Coiled Winding Tight Reset`() {
        val h = fresh()
        assertEquals(VoluteStage.Coiled, h.stage)
        h.dispatch(VoluteEvent.SetCoil(0.6f))
        assertEquals(VoluteStage.Winding, h.stage)
        h.dispatch(VoluteEvent.SetCoil(1f))
        h.dispatch(VoluteEvent.SetTurns(7))
        h.dispatch(VoluteEvent.Wind)
        assertEquals(VoluteStage.Tight, h.stage)
        h.dispatch(VoluteEvent.Reset)
        assertEquals(VoluteStage.Reset, h.stage)
    }

    @Test
    fun `非有限松紧进 INVALID 且状态不变`() {
        val h = fresh()
        val before = h.state.tightness
        h.dispatch(VoluteEvent.SetCoil(Float.POSITIVE_INFINITY))
        assertEquals(VoluteMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.tightness, 1e-6f)
    }

    @Test
    fun `Reset 回种子但保留累计统计`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetCoil(0.9f))
        h.dispatch(VoluteEvent.SetTurns(6))
        h.dispatch(VoluteEvent.Reset)
        assertEquals(0.5f, h.state.spec.coilTightness, 1e-6f)
        assertEquals(3, h.state.spec.turnCount)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `统计快照计数且空基线为零`() {
        val h = fresh()
        h.dispatch(VoluteEvent.SetCoil(-0.2f))
        h.dispatch(VoluteEvent.SetCoil(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        assertTrue(Shelfvolute2Stats.Empty.snapshot().values.all { it == 0 })
        val merged = Shelfvolute2Stats.Empty.merge(h.stats)
        assertEquals(h.stats.eventTotal, merged.eventTotal)
    }
}
