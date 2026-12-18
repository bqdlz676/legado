package io.legado.app.ui.map.season

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SeasonFogTransition] 单测：字段合法、不变量自检、插值端点 / 中点 / 超界 / NaN 安全。
 */
class SeasonFogTransitionTest {

    private fun model(
        initial: Double = 0.25,
        mid: Long = 0L,
        max: Long = 1000L,
        start: Double = 260.0,
        end: Double = 900.0,
    ) = SeasonFogTransition(
        fogStart = start,
        fogEnd = end,
        fogColorArgb = SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB,
        initialFog = initial,
        intermediateDurationMs = mid,
        maxDurationMs = max,
    )

    @Test
    fun `fallback is valid with legal defaults`() {
        val f = SeasonFogTransition.FALLBACK
        assertTrue(f.isValid)
        assertTrue(f.fogStart < f.fogEnd)
        assertTrue(f.initialFog in 0.0..1.0)
        assertTrue(f.intermediateDurationMs >= 0L)
        assertTrue(f.maxDurationMs >= 0L)
    }

    @Test
    fun `at zero returns initial fog concentration`() {
        val sample = model(initial = 0.25).at(0f)
        assertEquals(0.25, sample.concentration, 1e-9)
        assertEquals(SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB, sample.colorArgb)
    }

    @Test
    fun `at midpoint ramps to half on smoothstep`() {
        // 无平台段、initial 0、max 1000：中点 smoothstep(0.5) 等于 0.5。
        val sample = model(initial = 0.0, mid = 0L, max = 1000L).at(0.5f)
        assertEquals(0.5, sample.concentration, 1e-9)
    }

    @Test
    fun `at one saturates to full fog`() {
        val sample = model(initial = 0.25).at(1f)
        assertEquals(1.0, sample.concentration, 1e-9)
    }

    @Test
    fun `out of range and NaN progress stay safe`() {
        val m = model(initial = 0.25)
        listOf(2f, -1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { raw ->
            val c = m.at(raw).concentration
            assertTrue("concentration out of range for $raw", c in 0.0..1.0)
        }
        // NaN 与无穷按 0 处理：回到起点浓度。
        assertEquals(0.25, m.at(Float.NaN).concentration, 1e-9)
        assertEquals(0.25, m.at(Float.POSITIVE_INFINITY).concentration, 1e-9)
    }

    @Test
    fun `invalid start not before end is flagged`() {
        assertFalse(model(start = 900.0, end = 260.0).isValid)
        assertFalse(model(start = 260.0, end = 260.0).isValid)
        assertTrue(model(start = 260.0, end = 900.0).isValid)
    }

    @Test
    fun `max equal intermediate duration is still valid`() {
        // 相等即无平台段：at() 退化为整段起升，口径合法，isValid 不应判否。
        assertTrue(model(mid = 800L, max = 800L).isValid)
    }

    @Test
    fun `max below intermediate duration is flagged invalid`() {
        assertFalse(model(mid = 1000L, max = 800L).isValid)
    }

    @Test
    fun `at stays safe when max below intermediate or progress NaN`() {
        // 非法时长组合不进渲染，但 at() 仍须兜底不抛、浓度钳在 0..1。
        val m = model(mid = 1000L, max = 800L)
        listOf(0f, 0.5f, 1f, 2f, -1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { raw ->
            val c = m.at(raw).concentration
            assertTrue("concentration out of range for $raw", c in 0.0..1.0)
        }
    }
}
