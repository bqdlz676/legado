package io.legado.app.core.text.layout.inkpath

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Width] 速度笔宽映射单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖写码单 ⑩ 速度为 0 取 baseW 标 stalled；末段收锋递减标 tapered；宽度全在钳制区间内。
 */
class WidthTest {

    private fun clean(x: Float, y: Float, tMs: Long = 0L, pressure: Float = 0.5f) =
        CleanSample(x = x, y = y, tMs = tMs, pressure = pressure, pressureClamped = false, timeFixed = false)

    /**
     * ⑩ 首段时间未推进 → stalled 取基准宽；末段按收锋比例递减；所有段宽落在 [minW, maxW]。
     * 夹具：(0,0,0) → (10,0,0) 时间未推进；(10,0,0) → (20,0,20) 正常推进后收锋。
     */
    @Test
    fun stalledTaperedAndWidthsInsideRange() {
        val points = listOf(clean(0f, 0f, 0L), clean(10f, 0f, 0L), clean(20f, 0f, 20L))
        val out = Width.width(
            points = points,
            baseW = 4f,
            fastW = 2f,
            slowW = 6f,
            minW = 0.5f,
            maxW = 12f,
            taperRatio = 0.5f,
        )
        assertEquals(1, out.stalled)
        assertEquals(1, out.tapered)
        assertEquals(4f, out.widths[0], 1e-6f)
        // 末段收锋：原快写宽 2，×0.5 后应小于 2。
        assertTrue(out.widths[1] < 2f)
        for (width in out.widths) {
            assertTrue(width >= 0.5f && width <= 12f)
        }
    }

    /** 基准笔宽非正判 invalid，回落默认基准宽；改坏回落会让零宽 / 负宽进渲染。 */
    @Test
    fun nonPositiveBaseWidthIsInvalidAndFallsBack() {
        val points = listOf(clean(0f, 0f, 0L), clean(10f, 0f, 10L))
        val out = Width.width(points, baseW = 0f)
        assertEquals(1, out.invalid)
        for (width in out.widths) {
            assertTrue(width > 0f)
        }
    }
}
