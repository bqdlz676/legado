package io.legado.app.core.typescale.step

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号档位层单测（纯 JVM，只用 org.junit）。
 * 覆盖：等差 / 倍率序列生成、清洗去重、最近档对齐、等距取低、越界回退、跃迁留痕与非法兜底。
 * 浮点比较一律带 1e-6f 容差；本层为绝对字号口径，无 px/sp 换算。
 */
class StepTypescaleTest {

    private val scale: StepScale = StepScale.arithmetic(12f, 20f, 2f) // 12,14,16,18,20

    // —— StepScale 序列生成 ——

    @Test
    fun `arithmetic scale has rung count and ends`() {
        assertEquals(5, scale.size)
        assertEquals(12f, scale.first, 1e-6f)
        assertEquals(20f, scale.last, 1e-6f)
        assertTrue(scale.isValid)
    }

    @Test
    fun `ratio scale grows monotonically`() {
        val ratio = StepScale.byRatio(10f, 80f, 2f) // 10,20,40,80
        assertEquals(4, ratio.size)
        assertEquals(10f, ratio.at(0), 1e-6f)
        assertEquals(80f, ratio.at(3), 1e-6f)
        assertTrue(ratio.isValid)
    }

    @Test
    fun `invalid params yield empty invalid scale`() {
        val bad = StepScale.arithmetic(20f, 10f, 2f)
        assertEquals(0, bad.size)
        assertFalse(bad.isValid)
        val badRatio = StepScale.byRatio(10f, 20f, 0.5f)
        assertFalse(badRatio.isValid)
    }

    @Test
    fun `of dedupes near-equal rungs and drops non-positive`() {
        val cleaned = StepScale.of(listOf(-3f, 0f, 12f, 12.00001f, 16f, 18f))
        assertEquals(3, cleaned.size) // 12 附近两档按容差并为一档
        assertEquals(12f, cleaned.at(0), 1e-4f)
        assertEquals(18f, cleaned.at(2), 1e-6f)
    }

    // —— StepAlign 对齐 ——

    @Test
    fun `align hits exact rung`() {
        val r = StepAlign.align(scale, 16f)
        assertEquals(2, r.index)
        assertEquals(16f, r.rung, 1e-6f)
        assertTrue(r.exact)
        assertFalse(r.tieToLower)
    }

    @Test
    fun `align snaps to nearest when between rungs`() {
        val r = StepAlign.align(scale, 15.1f) // 离 16 更近
        assertEquals(2, r.index)
        assertEquals(16f, r.rung, 1e-6f)
        assertFalse(r.exact)
    }

    @Test
    fun `align ties equidistant to lower rung`() {
        val r = StepAlign.align(scale, 15f) // 与 14、16 等距，取低档 14
        assertEquals(1, r.index)
        assertEquals(14f, r.rung, 1e-6f)
        assertTrue(r.tieToLower)
    }

    @Test
    fun `align rejects invalid scale`() {
        val empty = StepScale.empty()
        val r = StepAlign.align(empty, 15f)
        assertEquals(-1, r.index)
        assertFalse(r.exact)
    }

    // —— StepBounds 越界回退 ——

    @Test
    fun `clamp below minimum returns first rung`() {
        val r = StepBounds.clamp(scale, 4f)
        assertTrue(r.below)
        assertFalse(r.above)
        assertFalse(r.inRange)
        assertEquals(12f, r.rung, 1e-6f)
        assertEquals(0, r.index)
    }

    @Test
    fun `clamp above maximum returns last rung`() {
        val r = StepBounds.clamp(scale, 99f)
        assertTrue(r.above)
        assertFalse(r.below)
        assertEquals(20f, r.rung, 1e-6f)
        assertEquals(4, r.index)
    }

    @Test
    fun `clamp inside range keeps hit rung`() {
        val r = StepBounds.clamp(scale, 17f)
        assertTrue(r.inRange)
        assertFalse(r.below)
        assertFalse(r.above)
        // 17 与 16/18 等距，按契约就近取低一档 16。
        assertEquals(16f, r.rung, 1e-6f)
    }

    // —— StepTrail 跃迁留痕 ——

    @Test
    fun `trace stay when index unchanged`() {
        val trail = StepTrailRecorder.trace(scale, 2, 2, 1700L)
        assertTrue(trail is StepTrail.Stay)
        assertEquals(1700L, trail.nowMs)
    }

    @Test
    fun `trace move up records steps`() {
        val trail = StepTrailRecorder.trace(scale, 1, 4, 1800L)
        assertTrue(trail is StepTrail.MoveUp)
        assertEquals(3, (trail as StepTrail.MoveUp).steps)
        assertEquals(4, trail.toIndex)
    }

    @Test
    fun `trace move down records steps`() {
        val trail = StepTrailRecorder.trace(scale, 4, 1, 1900L)
        assertTrue(trail is StepTrail.MoveDown)
        assertEquals(3, (trail as StepTrail.MoveDown).steps)
    }

    @Test
    fun `trace invalid on out of range index`() {
        val trail = StepTrailRecorder.trace(scale, 2, 9, 2000L)
        assertTrue(trail is StepTrail.Invalid)
        assertEquals("index-out-of-range", (trail as StepTrail.Invalid).reason)
    }

    @Test
    fun `trace invalid when scale empty`() {
        val trail = StepTrailRecorder.trace(StepScale.empty(), 0, 0, 2100L)
        assertTrue(trail is StepTrail.Invalid)
        assertEquals("scale-invalid", (trail as StepTrail.Invalid).reason)
    }
}
