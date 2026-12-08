package io.legado.app.core.host.inksepia2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 乌贼墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inksepia2HostTest {

    private fun fresh() = Inksepia2Host(SepiaSpec(extractRatio = 0.5f, saltRatio = 0.5f))

    @Test
    fun `判据6 初始为 Thin 且浓度回读种子未固定`() {
        val h = fresh()
        assertEquals(SepiaStage.Thin, h.stage)
        // 0.5×0.8 + 0.5×0.18 = 0.4 + 0.09 = 0.49
        assertEquals(0.49f, h.state.density, 1e-6f)
        assertFalse(h.state.fixed)
    }

    @Test
    fun `判据1 提取率小于零钳到零`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(-0.3f))
        assertEquals(0f, h.state.spec.extractRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据1 提取率大于一钳到一`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(1.6f))
        assertEquals(1f, h.state.spec.extractRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据2 盐料小于零钳到零`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetSalt(-0.15f))
        assertEquals(0f, h.state.spec.saltRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据2 盐料大于一钳到一`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetSalt(1.25f))
        assertEquals(1f, h.state.spec.saltRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据1 构造提取率越界抛 IllegalArgumentException`() {
        var thrown = false
        try {
            SepiaSpec(extractRatio = 1.2f, saltRatio = 0.5f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 构造盐料越界抛 IllegalArgumentException`() {
        var thrown = false
        try {
            SepiaSpec(extractRatio = 0.5f, saltRatio = -0.2f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据3 浓度按公式折算`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(0.7f))
        h.dispatch(SepiaEvent.SetSalt(0.5f))
        // 0.7×0.8 + 0.5×0.18 = 0.56 + 0.09 = 0.65
        assertEquals(0.65f, h.state.density, 1e-6f)
    }

    @Test
    fun `判据3 浓度不越上界`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(1f))
        h.dispatch(SepiaEvent.SetSalt(1f))
        // 0.8 + 0.18 = 0.98，断言落在 [0,1] 内。
        assertTrue(h.state.density <= 1f)
        assertTrue(h.state.density >= 0f)
        assertEquals(0.98f, h.state.density, 1e-6f)
    }

    @Test
    fun `判据4 固定后浓度过闸入 Fixed`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(1f))
        h.dispatch(SepiaEvent.SetSalt(1f))
        h.dispatch(SepiaEvent.Fix)
        assertEquals(SepiaStage.Fixed, h.stage)
        assertTrue(h.state.fixed)
        assertEquals(SepiaMark.FIXED, h.lastMark)
        assertEquals(1, h.stats.fixedCount)
    }

    @Test
    fun `判据4 浓度未过闸固定判否留 Thick`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(0.2f))
        h.dispatch(SepiaEvent.SetSalt(0.2f))
        h.dispatch(SepiaEvent.Fix)
        assertEquals(SepiaStage.Thick, h.stage)
        assertFalse(h.state.fixed)
        assertFalse(h.state.density > 0.55f)
    }

    @Test
    fun `判据5 连续同参幂等`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(0.4f))
        h.dispatch(SepiaEvent.SetSalt(0.3f))
        h.dispatch(SepiaEvent.SetExtract(0.4f))
        h.dispatch(SepiaEvent.SetSalt(0.3f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(SepiaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据5 重复 Fix 幂等`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(1f))
        h.dispatch(SepiaEvent.SetSalt(1f))
        h.dispatch(SepiaEvent.Fix)
        h.dispatch(SepiaEvent.Fix)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(SepiaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据6 状态路径覆盖 Thin Thick Fixed Reset`() {
        val h = fresh()
        assertEquals(SepiaStage.Thin, h.stage)
        h.dispatch(SepiaEvent.SetExtract(0.6f))
        assertEquals(SepiaStage.Thick, h.stage)
        h.dispatch(SepiaEvent.SetExtract(1f))
        h.dispatch(SepiaEvent.SetSalt(1f))
        h.dispatch(SepiaEvent.Fix)
        assertEquals(SepiaStage.Fixed, h.stage)
        h.dispatch(SepiaEvent.Reset)
        assertEquals(SepiaStage.Reset, h.stage)
    }

    @Test
    fun `非有限提取率进 INVALID 且状态不变`() {
        val h = fresh()
        val before = h.state.density
        h.dispatch(SepiaEvent.SetExtract(Float.NaN))
        assertEquals(SepiaMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.density, 1e-6f)
    }

    @Test
    fun `Reset 回种子但保留累计统计`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(0.9f))
        h.dispatch(SepiaEvent.SetSalt(0.8f))
        h.dispatch(SepiaEvent.Reset)
        assertEquals(0.5f, h.state.spec.extractRatio, 1e-6f)
        assertEquals(0.5f, h.state.spec.saltRatio, 1e-6f)
        assertFalse(h.state.fixed)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `统计快照计数且空基线为零`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(-0.2f))
        h.dispatch(SepiaEvent.SetExtract(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        assertTrue(Inksepia2Stats.Empty.snapshot().values.all { it == 0 })
        val merged = Inksepia2Stats.Empty.merge(h.stats)
        assertEquals(h.stats.eventTotal, merged.eventTotal)
    }

    @Test
    fun `非有限盐料进 INVALID 且状态不变`() {
        val h = fresh()
        val before = h.state.density
        h.dispatch(SepiaEvent.SetSalt(Float.POSITIVE_INFINITY))
        assertEquals(SepiaMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.density, 1e-6f)
    }

    @Test
    fun `浓度恰为闸门零点五五固定判否`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(0.6875f))
        h.dispatch(SepiaEvent.SetSalt(0f))
        // 0.6875×0.8 + 0×0.18 = 0.55，严格大于才固定，等于不入。
        assertEquals(0.55f, h.state.density, 1e-6f)
        h.dispatch(SepiaEvent.Fix)
        assertEquals(SepiaStage.Thick, h.stage)
        assertFalse(h.state.fixed)
    }

    @Test
    fun `复位在非法输入后回到种子且标记 PLAIN`() {
        val h = fresh()
        h.dispatch(SepiaEvent.SetExtract(Float.NaN))
        h.dispatch(SepiaEvent.Reset)
        assertEquals(SepiaStage.Reset, h.stage)
        assertEquals(SepiaMark.PLAIN, h.lastMark)
        assertFalse(h.state.fixed)
        assertEquals(0.5f, h.state.spec.extractRatio, 1e-6f)
    }
}
