package io.legado.app.core.host.inkindigo2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 靛青墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class IndigoHostTest {

    private fun fresh() = Inkindigo2Host(IndigoSpec(fermentRatio = 0.5f, limeRatio = 0.5f))

    @Test
    fun `判据6 初始为 Shallow 且浓度回读种子未开缸`() {
        val h = fresh()
        assertEquals(IndigoStage.Shallow, h.stage)
        // 0.5×0.7 + 0.5×0.28 = 0.35 + 0.14 = 0.49
        assertEquals(0.49f, h.state.depth, 1e-6f)
        assertFalse(h.state.vatOpen)
    }

    @Test
    fun `判据1 发酵比小于零钳到零`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(-0.3f))
        assertEquals(0f, h.state.spec.fermentRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据1 发酵比大于一钳到一`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(1.6f))
        assertEquals(1f, h.state.spec.fermentRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据2 石灰比小于零钳到零`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetLime(-0.15f))
        assertEquals(0f, h.state.spec.limeRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据2 石灰比大于一钳到一`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetLime(1.25f))
        assertEquals(1f, h.state.spec.limeRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据1 构造发酵比越界抛 IllegalArgumentException`() {
        var thrown = false
        try {
            IndigoSpec(fermentRatio = 1.2f, limeRatio = 0.5f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 构造石灰比越界抛 IllegalArgumentException`() {
        var thrown = false
        try {
            IndigoSpec(fermentRatio = 0.5f, limeRatio = -0.2f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据3 浓度按公式折算`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(0.7f))
        h.dispatch(IndigoEvent.SetLime(0.5f))
        // 0.7×0.7 + 0.5×0.28 = 0.49 + 0.14 = 0.63
        assertEquals(0.63f, h.state.depth, 1e-6f)
    }

    @Test
    fun `判据3 浓度不越上界`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(1f))
        h.dispatch(IndigoEvent.SetLime(1f))
        // 0.7 + 0.28 = 0.98，断言落在 [0,1] 内。
        assertTrue(h.state.depth <= 1f)
        assertTrue(h.state.depth >= 0f)
        assertEquals(0.98f, h.state.depth, 1e-6f)
    }

    @Test
    fun `判据4 开缸后浓度过闸入 Deep`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(1f))
        h.dispatch(IndigoEvent.SetLime(1f))
        h.dispatch(IndigoEvent.Open)
        assertEquals(IndigoStage.Deep, h.stage)
        assertTrue(h.state.vatOpen)
        assertEquals(IndigoMark.DEEP, h.lastMark)
        assertEquals(1, h.stats.deepCount)
    }

    @Test
    fun `判据4 浓度未过闸开缸判否留 Steeping`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(0.2f))
        h.dispatch(IndigoEvent.SetLime(0.2f))
        h.dispatch(IndigoEvent.Open)
        assertEquals(IndigoStage.Steeping, h.stage)
        assertFalse(h.state.vatOpen)
        assertFalse(h.state.depth > 0.5f)
    }

    @Test
    fun `判据5 连续同参幂等`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(0.4f))
        h.dispatch(IndigoEvent.SetLime(0.3f))
        h.dispatch(IndigoEvent.SetFerment(0.4f))
        h.dispatch(IndigoEvent.SetLime(0.3f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(IndigoMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据5 重复 Open 幂等`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(1f))
        h.dispatch(IndigoEvent.SetLime(1f))
        h.dispatch(IndigoEvent.Open)
        h.dispatch(IndigoEvent.Open)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(IndigoMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据6 状态路径覆盖 Shallow Steeping Deep Reset`() {
        val low = fresh()
        low.dispatch(IndigoEvent.SetFerment(0.2f))
        low.dispatch(IndigoEvent.SetLime(0.2f))
        low.dispatch(IndigoEvent.Open)
        assertEquals(IndigoStage.Steeping, low.stage)

        val high = fresh()
        assertEquals(IndigoStage.Shallow, high.stage)
        high.dispatch(IndigoEvent.SetFerment(1f))
        high.dispatch(IndigoEvent.SetLime(1f))
        high.dispatch(IndigoEvent.Open)
        assertEquals(IndigoStage.Deep, high.stage)
        high.dispatch(IndigoEvent.Reset)
        assertEquals(IndigoStage.Reset, high.stage)
    }

    @Test
    fun `非有限发酵比进 INVALID 且状态不变`() {
        val h = fresh()
        val before = h.state.depth
        h.dispatch(IndigoEvent.SetFerment(Float.NaN))
        assertEquals(IndigoMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.depth, 1e-6f)
    }

    @Test
    fun `Reset 回种子但保留累计统计`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(0.9f))
        h.dispatch(IndigoEvent.SetLime(0.8f))
        h.dispatch(IndigoEvent.Reset)
        assertEquals(0.5f, h.state.spec.fermentRatio, 1e-6f)
        assertEquals(0.5f, h.state.spec.limeRatio, 1e-6f)
        assertFalse(h.state.vatOpen)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `统计快照计数且空基线为零`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(-0.2f))
        h.dispatch(IndigoEvent.SetFerment(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        assertTrue(Inkindigo2Stats.Empty.snapshot().values.all { it == 0 })
        val merged = Inkindigo2Stats.Empty.merge(h.stats)
        assertEquals(h.stats.eventTotal, merged.eventTotal)
    }

    @Test
    fun `非有限石灰比进 INVALID 且状态不变`() {
        val h = fresh()
        val before = h.state.depth
        h.dispatch(IndigoEvent.SetLime(Float.NaN))
        assertEquals(IndigoMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.depth, 1e-6f)
    }

    @Test
    fun `INVALID 后复位回种子且标记 PLAIN`() {
        val h = fresh()
        h.dispatch(IndigoEvent.SetFerment(Float.POSITIVE_INFINITY))
        h.dispatch(IndigoEvent.Reset)
        assertEquals(IndigoStage.Reset, h.stage)
        assertEquals(IndigoMark.PLAIN, h.lastMark)
        assertEquals(0.5f, h.state.spec.fermentRatio, 1e-6f)
        assertEquals(0.5f, h.state.spec.limeRatio, 1e-6f)
    }
}
