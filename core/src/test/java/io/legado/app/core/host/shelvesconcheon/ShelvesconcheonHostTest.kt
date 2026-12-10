package io.legado.app.core.host.shelvesconcheon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 檐下垫圈状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 判据编号与 Model KDoc / Host 迁移要点一一对应。
 */
class ShelvesconcheonHostTest {

    private fun host(rings: Int = 3, depth: Float = 0.5f): ShelvesconcheonHost =
        ShelvesconcheonHost(EscutcheonSpec(seatDepth = depth, ringCount = rings))

    @Test
    fun `judge6 fresh host starts idle with baseline spec and zero load`() {
        val h = host()
        assertEquals(EscutcheonStage.Idle, h.stage)
        assertFalse(h.state.seated)
        assertEquals(0, h.state.ringLoad)
        assertEquals(0.5f, h.state.spec.seatDepth, 1e-6f)
        assertEquals(3, h.state.spec.ringCount)
    }

    @Test
    fun `judge1 depth below zero clamps to zero and counts clamped`() {
        val h = host()
        h.dispatch(EscutcheonEvent.Seat(-0.4f))
        assertEquals(0f, h.state.spec.seatDepth, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(EscutcheonMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `judge1 depth above one clamps to one`() {
        val h = host()
        h.dispatch(EscutcheonEvent.Seat(1.7f))
        assertEquals(1f, h.state.spec.seatDepth, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `judge1 inclusive bounds zero and one are not clamped`() {
        val h = host()
        h.dispatch(EscutcheonEvent.Seat(0f))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(EscutcheonMark.PLAIN, h.lastMark)
        h.dispatch(EscutcheonEvent.Seat(1f))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `judge2 rings below one clamp to one`() {
        val h = host()
        h.dispatch(EscutcheonEvent.SetRings(0))
        assertEquals(1, h.state.spec.ringCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(EscutcheonMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `judge2 rings above eight clamp to eight`() {
        val h = host()
        h.dispatch(EscutcheonEvent.SetRings(12))
        assertEquals(8, h.state.spec.ringCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `judge2 inclusive bounds one and eight are not clamped`() {
        val h = host(rings = 1)
        h.dispatch(EscutcheonEvent.SetRings(1))
        assertEquals(0, h.stats.clampedCount)
        h.dispatch(EscutcheonEvent.SetRings(8))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `judge3 first seat does not add ring load`() {
        val h = host(rings = 3)
        h.dispatch(EscutcheonEvent.Seat(0.5f))
        assertEquals(0, h.state.ringLoad)
        assertTrue(h.state.seated)
        assertEquals(EscutcheonStage.Seated, h.stage)
    }

    @Test
    fun `judge3 second seat while seated increments ring load by one`() {
        val h = host(rings = 3)
        h.dispatch(EscutcheonEvent.Seat(0.2f))
        h.dispatch(EscutcheonEvent.Seat(0.6f))
        assertEquals(1, h.state.ringLoad)
    }

    @Test
    fun `judge4 load greater than rings marks overloaded`() {
        val h = host(rings = 1)
        h.dispatch(EscutcheonEvent.Seat(0.2f))
        h.dispatch(EscutcheonEvent.Seat(0.4f))
        h.dispatch(EscutcheonEvent.Seat(0.6f))
        assertEquals(2, h.state.ringLoad)
        assertEquals(EscutcheonStage.Overloaded, h.stage)
        assertEquals(EscutcheonMark.OVERLOADED, h.lastMark)
        assertEquals(1, h.stats.overloadedCount)
    }

    @Test
    fun `judge4 load equal to rings is not overloaded`() {
        val h = host(rings = 2)
        h.dispatch(EscutcheonEvent.Seat(0.2f))
        h.dispatch(EscutcheonEvent.Seat(0.4f))
        assertEquals(1, h.state.ringLoad)
        assertFalse(h.state.ringLoad > h.state.spec.ringCount)
        assertEquals(EscutcheonStage.Seated, h.stage)
    }

    @Test
    fun `judge5 repeating same depth count stage is idempotent and load unchanged`() {
        val h = host(rings = 3)
        h.dispatch(EscutcheonEvent.Seat(0.5f))
        h.dispatch(EscutcheonEvent.Seat(0.5f))
        assertEquals(0, h.state.ringLoad)
        assertEquals(EscutcheonMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
        h.dispatch(EscutcheonEvent.Seat(0.5f))
        assertEquals(0, h.state.ringLoad)
        assertEquals(2, h.stats.idempotentCount)
    }

    @Test
    fun `judge6 unseat lands unseated and reset returns to idle`() {
        val h = host()
        h.dispatch(EscutcheonEvent.Seat(0.5f))
        h.dispatch(EscutcheonEvent.Unseat)
        assertEquals(EscutcheonStage.Unseated, h.stage)
        assertFalse(h.state.seated)
        h.dispatch(EscutcheonEvent.Reset)
        assertEquals(EscutcheonStage.Idle, h.stage)
        assertEquals(0, h.state.ringLoad)
    }

    @Test
    fun `boundary non finite depth is rejected and state untouched`() {
        val h = host()
        h.dispatch(EscutcheonEvent.Seat(Float.NaN))
        assertEquals(EscutcheonMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(EscutcheonStage.Idle, h.stage)
        h.dispatch(EscutcheonEvent.Seat(Float.POSITIVE_INFINITY))
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.dispatch(EscutcheonEvent.Seat(0.5f))
        h.dispatch(EscutcheonEvent.SetRings(4))
        h.dispatch(EscutcheonEvent.Reset)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `stats snapshot exposes counters and merge adds fields associatively`() {
        val h = host()
        h.dispatch(EscutcheonEvent.Seat(0.5f))
        h.dispatch(EscutcheonEvent.SetRings(4))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        val merged = ShelvesconcheonStats.Empty.merge(h.stats).merge(h.stats)
        assertEquals(h.stats.eventTotal * 2, merged.eventTotal)
        assertEquals(h.stats.successCount * 2, merged.successCount)
        assertTrue(ShelvesconcheonStats.Empty.snapshot().values.all { it == 0 })
    }

    // 构造基线下限钳制：环数 0、深度 -0.4 在构造时先钳到 1 / 0，回读基线规格。
    @Test
    fun `constructor clamps below baseline to lower bounds`() {
        val h = host(rings = 0, depth = -0.4f)
        assertEquals(1, h.state.spec.ringCount)
        assertEquals(0f, h.state.spec.seatDepth, 1e-6f)
        assertEquals(EscutcheonStage.Idle, h.stage)
        assertEquals(0, h.state.ringLoad)
    }

    // 构造基线上限钳制：环数 12、深度 1.7 在构造时先钳到 8 / 1，回读基线规格。
    @Test
    fun `constructor clamps above baseline to upper bounds`() {
        val h = host(rings = 12, depth = 1.7f)
        assertEquals(8, h.state.spec.ringCount)
        assertEquals(1f, h.state.spec.seatDepth, 1e-6f)
        assertEquals(EscutcheonStage.Idle, h.stage)
        assertEquals(0, h.state.ringLoad)
    }
}
